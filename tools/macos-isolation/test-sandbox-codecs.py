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
import tempfile
import uuid

def run(args, **kw):
    return subprocess.run([str(x) for x in args], check=True, timeout=30, **kw)

def limit_output():
    # Applies only to this synthetic child. Bound both redirected regular files.
    resource.setrlimit(resource.RLIMIT_FSIZE, (1024 * 1024, 1024 * 1024))

def execute(exe, args, data, root, expect_success=True):
    env = {"PATH": "/usr/bin:/bin", "LANG": "C", "LC_ALL": "C"}
    with tempfile.TemporaryFile(dir=root) as out, tempfile.TemporaryFile(dir=root) as err:
        result = subprocess.run([str(exe), *args], input=data, stdout=out, stderr=err,
                                env=env, cwd=exe.parent, timeout=20,
                                preexec_fn=limit_output)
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

def arguments(fmt, source, pcm=False):
    return ["-nostdin", "-loglevel", "error", "-max_alloc", "67108864",
            "-hwaccel", "none", "-threads", "1", "-probesize", "8388608",
            "-analyzeduration", "10000000", "-protocol_whitelist", "pipe,file",
            "-format_whitelist", fmt, "-f", fmt, "-i", source,
            "-map", "0:a:0", "-vn", "-sn", "-dn", "-map_metadata", "-1",
            "-map_chapters", "-1", "-ac", "2", "-ar", "44100", "-t", "1",
            "-c:a", "pcm_s16le" if pcm else "vorbis",
            *( [] if pcm else ["-strict", "-2", "-q:a", "5"] ),
            "-threads", "1", "-f", "s16le" if pcm else "ogg",
            "-fs", "1048576", "pipe:1"]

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
        if external.read_bytes() != wav:
            raise AssertionError("External synthetic input modified")
        # No cleanup of OS-managed app containers outside this owned fixture.

if __name__ == "__main__":
    main()
