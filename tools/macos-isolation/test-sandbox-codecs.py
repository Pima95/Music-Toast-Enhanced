#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Development-only actual FFmpeg App Sandbox experiment. Never ship this
ad hoc app. The complete input archive and original extracted files are unchanged."""
import os
import pathlib
import plistlib
import re
import resource
import shutil
import subprocess
import sys
import struct
import tempfile
import uuid

def run(args, **kw):
    return subprocess.run([str(x) for x in args], check=True, timeout=30, **kw)

def limit_output():
    # Applies only to this synthetic child. Bound both redirected regular files.
    resource.setrlimit(resource.RLIMIT_FSIZE, (1024 * 1024, 1024 * 1024))

def execute(exe, args, data, root, expect_success=True, input_file=None):
    env = {"PATH": "/usr/bin:/bin", "LANG": "C", "LC_ALL": "C"}
    with tempfile.TemporaryFile(dir=root) as out, tempfile.TemporaryFile(dir=root) as err:
        options = dict(stdout=out, stderr=err, env=env, cwd=exe.parent,
                       timeout=20, preexec_fn=limit_output, close_fds=True)
        if input_file is None:
            result = subprocess.run([str(exe), *args], input=data, **options)
        else:
            # Only the read-only, already-open input descriptor crosses the
            # boundary; no input pathname or arbitrary directory grant.
            with input_file.open("rb") as source:
                result = subprocess.run([str(exe), *args], stdin=source, **options)
        out.seek(0)
        err.seek(0)
        audio = out.read(1024 * 1024 + 1)
        diagnostic = err.read(1024 * 1024 + 1)
        if len(audio) > 1024 * 1024 or len(diagnostic) > 1024 * 1024:
            raise AssertionError("Synthetic conversion output limit")
        if expect_success and (result.returncode != 0 or not audio):
            raise AssertionError("Signed decoder conversion failed: " +
                                 diagnostic[:4096].decode("utf-8", "replace"))
        if not expect_success:
            # Require actual filesystem denial, not an arbitrary dyld or codec error.
            message = diagnostic.decode("utf-8", "replace")
            if result.returncode <= 0 or audio or not (
                    "Operation not permitted" in message or "Permission denied" in message):
                raise AssertionError("Expected explicit denied external file read: " + message[:4096])
        return audio

def arguments(fmt, source, pcm=False, wave_output=False):
    # The file protocol is enabled only for the explicit external-file
    # positive/negative control. Ordinary inherited inputs need no path access.
    protocol = "fd" if source == "fd:" else "pipe" if source == "pipe:0" else "file"
    mov_options = ["-enable_drefs", "0", "-use_absolute_path", "0"] if fmt == "mov" else []
    return ["-nostdin", "-loglevel", "error", "-max_alloc", "67108864",
            "-hwaccel", "none", "-threads", "1", "-probesize", "8388608",
            "-analyzeduration", "10000000", "-protocol_whitelist", protocol,
            "-format_whitelist", fmt, "-f", fmt, *mov_options, "-i", source,
            "-map", "0:a:0", "-vn", "-sn", "-dn", "-map_metadata", "-1",
            "-map_chapters", "-1", "-ac", "2", "-ar", "44100", "-t", "1",
            "-c:a", "pcm_s16le" if pcm else "vorbis",
            *([] if pcm else ["-strict", "-2", "-q:a", "5"]),
            "-threads", "1", "-f", "wav" if wave_output else "s16le" if pcm else "ogg",
            "-fs", "1048576", "fd:" if wave_output else "pipe:1"]

def padded_tail_index(path):
    # Synthetic ordinary MOV/MP4 (no faststart). Insert a legal free box
    # immediately before the final moov; media offsets in earlier mdat remain
    # unchanged. This separates the index and media by > 256 KiB and exercises
    # seeking on the inherited regular file rather than a stream-only fixture.
    if path.stat().st_size > 1024 * 1024:
        raise AssertionError("Synthetic MOV/MP4 exceeds fixture limit")
    data = path.read_bytes()
    offset = 0
    mdat = None
    moov = None
    while offset < len(data):
        if len(data) - offset < 8:
            raise AssertionError("Truncated synthetic atom")
        size, kind = struct.unpack_from(">I4s", data, offset)
        if size < 8 or offset + size > len(data):
            raise AssertionError("Unexpected synthetic atom layout")
        if kind == b"mdat":
            mdat = offset
        if kind == b"moov":
            moov = offset
        offset += size
    if mdat is None or moov is None or mdat >= moov:
        raise AssertionError("Expected ordinary tail-index media")
    length = 256 * 1024
    padding = struct.pack(">I4s", length, b"free") + bytes(length - 8)
    path.write_bytes(data[:moov] + padding + data[moov:])
    return path

def main():
    if os.uname().sysname != "Darwin" or len(sys.argv) != 3:
        raise RuntimeError("Requires actual macOS and verified local decoder")
    original, media = (pathlib.Path(x).resolve(strict=True) for x in sys.argv[1:])
    if original.name != "ffmpeg" or not original.parent.name.startswith("mte-decoder-"):
        raise AssertionError("Unexpected extracted decoder path")
    with tempfile.TemporaryDirectory(prefix="mte-sandbox-codecs-", dir=pathlib.Path.home()) as folder:
        root = pathlib.Path(folder)
        app = root / "MteCodecProbe.app"
        macos = app / "Contents" / "MacOS"
        macos.mkdir(parents=True)
        executable = macos / "ffmpeg"
        ident = "io.github.pima95.mte.codecprobe." + uuid.uuid4().hex
        (app / "Contents" / "Info.plist").write_bytes(plistlib.dumps({
            "CFBundleIdentifier": ident, "CFBundleExecutable": "ffmpeg",
            "CFBundleName": "MTE synthetic codec probe", "CFBundlePackageType": "APPL",
            "CFBundleVersion": "1", "LSBackgroundOnly": True,
        }))
        members = []
        total = 0
        for source in sorted(original.parent.iterdir()):
            if source.is_symlink() or not source.is_file():
                raise AssertionError("Unexpected extraction member")
            if source.name != "ffmpeg" and not source.name.endswith(".dylib"):
                continue
            if not re.fullmatch(r"[A-Za-z0-9._+-]+", source.name):
                raise AssertionError("Unexpected library name")
            total += source.stat().st_size
            if len(members) >= 256 or total > 512 * 1024 * 1024:
                raise AssertionError("Decoder copy exceeds limits")
            target = macos / source.name
            shutil.copyfile(source, target)
            target.chmod(0o700)
            members.append(target)
        if executable not in members:
            raise AssertionError("Missing packaged executable")
        names = {p.name for p in members}
        # Relocate only dependencies with a matching verified copied library.
        # Keep macOS system libraries; reject unknown third-party load paths.
        # The CLI/dylib copies are modified, not the original archive.
        for member in members:
            listing = run(["/usr/bin/otool", "-L", member], stdout=subprocess.PIPE,
                          text=True).stdout.splitlines()[1:]
            for line in listing:
                dependency = line.strip().split(" (compatibility version ", 1)[0]
                if not dependency:
                    continue
                if dependency.startswith(("/usr/lib/", "/System/Library/")):
                    continue
                name = pathlib.PurePosixPath(dependency).name
                if name not in names or not name.endswith(".dylib"):
                    raise AssertionError("Unresolved non-system dependency: " + dependency)
                if member.name.endswith(".dylib") and name == member.name:
                    continue  # install ID, not a dependency
                replacement = "@loader_path/" + name
                if dependency != replacement:
                    run(["/usr/bin/install_name_tool", "-change", dependency, replacement, member])
        # Ad hoc development signatures only, without hardened-runtime/library
        # validation assertions. No disable-library-validation entitlement.
        for member in members:
            if member != executable:
                run(["/usr/bin/codesign", "--force", "--sign", "-", member])
                run(["/usr/bin/codesign", "--verify", "--strict", member])
        entitlements = root / "codec.entitlements"
        entitlements.write_bytes(plistlib.dumps({"com.apple.security.app-sandbox": True}))
        # Positive control of the identical relocated executable before sandbox signing.
        run(["/usr/bin/codesign", "--force", "--sign", "-", app])
        external = root / "external.wav"
        wav = (media / "input.wav").read_bytes()
        external.write_bytes(wav)
        execute(executable, arguments("wav", str(external)), b"", root)
        seekable = []
        for extension in ("mp4", "mov"):
            fixture = root / ("tail-index." + extension)
            # Trusted synthetic sine only, produced before sandbox signing.
            run([executable, "-nostdin", "-loglevel", "error",
                 "-f", "lavfi", "-i", "sine=frequency=440:duration=1.5",
                 "-c:a", "aac", "-threads", "1", "-fs", "1048576", fixture],
                cwd=macos, env={"PATH": "/usr/bin:/bin", "LANG": "C", "LC_ALL": "C"})
            seekable.append((extension, padded_tail_index(fixture)))
        run(["/usr/bin/codesign", "--force", "--sign", "-", "--identifier", ident,
             "--entitlements", entitlements, app])
        run(["/usr/bin/codesign", "--verify", "--strict", "--verbose=2", app])
        signed = run(["/usr/bin/codesign", "-d", "--entitlements", ":-", app],
                     stdout=subprocess.PIPE).stdout
        if plistlib.loads(signed) != {"com.apple.security.app-sandbox": True}:
            raise AssertionError("Unexpected decoder entitlements")
        execute(executable, arguments("wav", str(external)), b"", root, expect_success=False)
        print("Signed packaged FFmpeg explicitly refused external synthetic WAV", flush=True)
        mp3 = (media / "input.mp3").read_bytes()
        for fmt, data in [("wav", wav), ("mp3", mp3)]:
            audio = execute(executable, arguments(fmt, "pipe:0"), data, root)
            with (media / ("out-" + fmt + ".ogg")).open("xb") as output:
                output.write(audio)
        pcm = execute(executable, arguments("ogg", "pipe:0", True),
                      (media / "out-wav.ogg").read_bytes(), root)
        with (media / "out-pcm.raw").open("xb") as output:
            output.write(pcm)
        for extension, fixture in seekable:
            original_bytes = fixture.read_bytes()
            # First show that the same file cannot be reopened by pathname.
            execute(executable, arguments("mov", str(fixture)), b"", root, expect_success=False)
            audio = execute(executable, arguments("mov", "fd:"), None, root,
                            input_file=fixture)
            with (media / ("out-" + extension + ".ogg")).open("xb") as output:
                output.write(audio)
            if fixture.read_bytes() != original_bytes:
                raise AssertionError("Read-only inherited source changed")
            print("Sandboxed " + extension + ": tail-index conversion via read-only inherited descriptor", flush=True)
        wave = execute(executable, arguments("ogg", "pipe:0", pcm=True, wave_output=True),
                       (media / "out-wav.ogg").read_bytes(), root)
        with (media / "out-seek.wav").open("xb") as output:
            output.write(wave)
        if external.read_bytes() != wav:
            raise AssertionError("External synthetic input modified")
        # No cleanup of OS-managed app containers outside this owned fixture.

if __name__ == "__main__":
    main()
