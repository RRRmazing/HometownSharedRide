"""Focused local Android acceptance, preserving physical-phone app data.

Build deviceCheck + deviceCheckAndroidTest first. Supply a migrated, seeded
dedicated local test_* database backend. Never points the app at cloud data.
"""
import argparse
import hashlib
import io
import json
from pathlib import Path
import re
import subprocess
import tarfile
from datetime import datetime

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "cn.hometown.ride.devicecheck"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--serial", required=True)
    parser.add_argument("--adb", required=True)
    parser.add_argument("--adb-port", type=int, default=5038)
    parser.add_argument("--port", type=int, default=18013)
    parser.add_argument("--physical", action="store_true")
    parser.add_argument("--class-name", default="cn.hometown.ride.HandoffDriverJourneyTest")
    parser.add_argument("--output-name")
    args = parser.parse_args()
    output_name = args.output_name or ("handoff-phone" if args.physical else "handoff-emulator")
    if not re.fullmatch(r"[a-zA-Z0-9_-]+",output_name):
        raise ValueError("Invalid output name")
    output = ROOT / "artifacts" / output_name
    output.mkdir(parents=True, exist_ok=True)
    adb = [args.adb, "-P", str(args.adb_port), "-s", args.serial]

    def run(*command, data=None, timeout=90):
        result = subprocess.run(adb + list(command), input=data, capture_output=True, timeout=timeout)
        if result.returncode:
            raise RuntimeError(f"ADB action failed ({command[0]}): {result.stderr.decode(errors='replace')}")
        return result.stdout

    def app_shell(command):
        return run("shell", "run-as", PACKAGE, "sh", "-c", "'" + command + "'")

    def manifest(archive):
        with tarfile.open(fileobj=io.BytesIO(archive)) as tar:
            return {m.name: hashlib.sha256(tar.extractfile(m).read()).hexdigest()
                    for m in tar.getmembers() if m.isfile() and not m.name.startswith(("./cache/", "./code_cache/"))}

    def archive():
        run("shell", "am", "force-stop", PACKAGE)
        return run("exec-out", "run-as", PACKAGE, "tar", "-cf", "-", ".")

    def clear_owned_data():
        # Never pm clear: preserve package permissions and system settings.
        cwd = run("shell", "run-as", PACKAGE, "pwd").decode().strip()
        if cwd not in (f"/data/user/0/{PACKAGE}", f"/data/data/{PACKAGE}"):
            raise RuntimeError("Unexpected app data directory; refusing reset")
        names = run("shell", "run-as", PACKAGE, "ls", "-A").decode().split()
        names = [name for name in names if name != "lib"]
        if any(not re.fullmatch(r"[A-Za-z0-9_][A-Za-z0-9_.-]*", name) for name in names):
            raise RuntimeError("Unexpected data filename; refusing reset")
        if names:
            app_shell("rm -rf -- " + " ".join(names))

    emulator = run("shell", "getprop", "ro.kernel.qemu").decode().strip() == "1"
    if args.physical == emulator:
        raise RuntimeError("Device type does not match --physical")
    backup = None
    backup_path = ROOT / ".runtime" / f"handoff-phone-{datetime.now():%Y%m%d-%H%M%S}.tar"
    if args.physical:
        backup = archive()
        original = manifest(backup)
        if not any("shared_prefs/" in name for name in original):
            raise RuntimeError("No preferences in backup; refusing test")
        backup_path.parent.mkdir(exist_ok=True)
        backup_path.write_bytes(backup)
        print(f"Full app backup verified: {len(original)} persistent files", flush=True)
    passed = False
    restored = False
    reverse_created = False
    try:
        run("install", "-r", str(ROOT / "app/build/outputs/apk/deviceCheck/app-deviceCheck.apk"))
        run("install", "-r", str(ROOT / "app/build/outputs/apk/androidTest/deviceCheck/app-deviceCheck-androidTest.apk"))
        clear_owned_data()
        run("reverse", f"tcp:{args.port}", f"tcp:{args.port}")
        reverse_created = True
        result = run("shell", "am", "instrument", "-w", "-e", "class",
                     args.class_name, "-e", "backendUrl",
                     f"http://127.0.0.1:{args.port}/", "-e", "allowBackedUpDevice",
                     str(args.physical).lower(), f"{PACKAGE}.test/androidx.test.runner.AndroidJUnitRunner", timeout=420)
        text = result.decode(errors="replace")
        (output / "instrumentation.txt").write_text(text, encoding="utf-8")
        print(text, flush=True)
        run("pull", f"/sdcard/Android/data/{PACKAGE}/files/.", str(output))
        passed = "OK (1 test)" in text
    finally:
        run("shell", "am", "force-stop", PACKAGE)
        if reverse_created:
            # Cleanup must not prevent restoring the user's backup.
            try:
                subprocess.run(adb + ["reverse", "--remove", f"tcp:{args.port}"], capture_output=True, timeout=15)
            except (subprocess.TimeoutExpired, OSError):
                print("USB forward cleanup failed; continuing app data restore", flush=True)
        if backup is not None:
            clear_owned_data()
            # Push a readable archive: exec-out is an output channel and may
            # never deliver stdin/EOF reliably on Windows adb.
            remote = "/data/local/tmp/" + backup_path.name
            run("push", str(backup_path), remote)
            run("shell", "chmod", "644", remote)
            run("shell", "run-as", PACKAGE, "tar", "-xf", remote)
            run("shell", "rm", "-f", remote)
            restored = manifest(archive()) == original
            if not restored:
                raise RuntimeError(f"Restore mismatch; backup retained at {backup_path}")
            backup_path.unlink()
            print(f"Restored app data: {len(original)} persistent files, zero differences", flush=True)
            run("shell", "am", "start", "-W", "-n", f"{PACKAGE}/cn.hometown.ride.MainActivity")
        summary = {"physical": args.physical, "passed": passed, "restored": restored,
                   "apk_sha256": hashlib.sha256((ROOT / "app/build/outputs/apk/deviceCheck/app-deviceCheck.apk").read_bytes()).hexdigest()}
        (output / "summary.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    if not passed:
        raise SystemExit("Focused UI journey failed; see instrumentation.txt")


if __name__ == "__main__":
    main()
