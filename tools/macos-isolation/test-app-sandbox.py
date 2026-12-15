#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Disposable App Sandbox feasibility probe. No user media, external network,
entitlement exceptions, or host security policy changes."""
import os
import pathlib
import plistlib
import socket
import subprocess
import tempfile
import uuid

SOURCE = pathlib.Path(__file__).resolve().with_name("SandboxProbe.c")
def run(args, **kw):
    return subprocess.run([str(x) for x in args], check=True, timeout=30, **kw)

def main():
    if os.uname().sysname != "Darwin":
        raise RuntimeError("Requires actual macOS")
    # Use an ordinary synthetic file outside the new app's container. Do not
    # use Downloads/Documents/Desktop, which may have unrelated TCC protection.
    with tempfile.TemporaryDirectory(prefix="mte-sandbox-test-", dir=pathlib.Path.home()) as folder:
        root = pathlib.Path(folder)
        secret = root / "synthetic.txt"
        secret.write_bytes(b"synthetic-only")
        app = root / "MteSandboxProbe.app"
        macos = app / "Contents" / "MacOS"
        macos.mkdir(parents=True)
        executable = macos / "MteSandboxProbe"
        control = root / "control"
        ident = "io.github.pima95.mte.sandboxprobe." + uuid.uuid4().hex
        (app / "Contents" / "Info.plist").write_bytes(plistlib.dumps({
            "CFBundleIdentifier": ident, "CFBundleExecutable": executable.name,
            "CFBundleName": "MTE synthetic sandbox probe",
            "CFBundlePackageType": "APPL", "CFBundleVersion": "1",
            "CFBundleShortVersionString": "1.0", "LSBackgroundOnly": True,
        }))
        entitlements = root / "probe.entitlements"
        entitlements.write_bytes(plistlib.dumps({"com.apple.security.app-sandbox": True}))
        run(["/usr/bin/clang", "-Wall", "-Wextra", "-Werror", "-O2", SOURCE, "-o", control])
        executable.write_bytes(control.read_bytes())
        executable.chmod(0o700)
        run(["/usr/bin/codesign", "--force", "--sign", "-", "--identifier", ident,
             "--options", "runtime", "--entitlements", entitlements, app])
        run(["/usr/bin/codesign", "--verify", "--strict", "--verbose=2", app])
        signed = run(["/usr/bin/codesign", "-d", "--entitlements", ":-", app],
                     stdout=subprocess.PIPE).stdout
        if plistlib.loads(signed) != {"com.apple.security.app-sandbox": True}:
            raise AssertionError("Unexpected signed entitlements")
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as listener:
            listener.bind(("127.0.0.1", 0))
            listener.listen(4)
            port = listener.getsockname()[1]
            def positive():
                run([control, "control", secret, port])
                listener.settimeout(3)
                conn, _ = listener.accept()
                conn.close()
            positive()
            # Capture only the fixed synthetic probe's stdout. Any launch
            # failure or unexpected errno fails the gate, rather than claiming
            # a sandbox based on signature alone.
            result = run([executable, "sandbox", secret, port], stdout=subprocess.PIPE)
            print(result.stdout.decode("ascii").strip(), flush=True)
            listener.settimeout(0.5)
            try:
                conn, _ = listener.accept()
            except TimeoutError:
                pass
            else:
                conn.close()
                raise AssertionError("Sandboxed probe reached loopback listener")
            positive()
        if secret.read_bytes() != b"synthetic-only":
            raise AssertionError("Synthetic host file changed")
        print("macOS App Sandbox synthetic probe: outside file read/write and loopback explicitly denied; positive controls and stdout passed")
        # An OS-created container may remain in the ephemeral CI runner.
        # Do not recursively sweep ~/Library/Containers or touch unrelated data.

if __name__ == "__main__":
    main()
