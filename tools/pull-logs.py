#!/usr/bin/env python3
"""Read-only ADB logcat helper for Project_Waifu_Android.

Windows-friendly, stdlib-only Python 3 script targeting Xiaomi Civi 2 (or any
Android device over USB / wireless ADB) without requiring Android Studio.

All output is automatically scrubbed for common API keys, bearer tokens, and
sensitive query parameters while preserving UTF-8 text (including Burmese logs).
"""

from __future__ import annotations

import argparse
from datetime import datetime
from pathlib import Path
import re
import subprocess
import sys
from typing import Callable, Optional, Sequence

DEFAULT_PACKAGE = "com.phoesai.waifuagent"
DEFAULT_LINES = 500
DEFAULT_ADB_TIMEOUT_SEC = 30

# Ordered so more specific prefixes (e.g. sk-or-) match before generic ones (sk-).
_REDACTION_PATTERNS: tuple[tuple[re.Pattern[str], str], ...] = (
    (re.compile(r"AIza[0-9A-Za-z_\-]{20,}"), "[REDACTED_GOOGLE_KEY]"),
    (re.compile(r"gsk_[0-9A-Za-z_\-]{16,}"), "[REDACTED_GROQ_KEY]"),
    (re.compile(r"sk-or-[0-9A-Za-z_\-]{16,}"), "[REDACTED_OPENROUTER_KEY]"),
    (re.compile(r"sk-[0-9A-Za-z_\-]{16,}"), "[REDACTED_API_KEY]"),
    (re.compile(r"(?i)(Bearer\s+)[A-Za-z0-9\-._~+/]+=*"), r"\1[REDACTED]"),
    (re.compile(r"(?i)([?&](?:key|token|auth)=)[^&\s\"'<>]+"), r"\1[REDACTED]"),
)

_PID_RE = re.compile(r"^\d+$")


def _configure_utf8_streams() -> None:
    """Best-effort UTF-8 console setup for Windows terminals (Burmese-safe)."""
    for stream in (sys.stdout, sys.stderr):
        reconfigure = getattr(stream, "reconfigure", None)
        if callable(reconfigure):
            try:
                reconfigure(encoding="utf-8", errors="replace")
            except (OSError, ValueError):
                pass


def redact_secrets(text: str) -> str:
    """Redact common API keys, bearer tokens, and URL auth query params."""
    scrubbed = text
    for pattern, replacement in _REDACTION_PATTERNS:
        scrubbed = pattern.sub(replacement, scrubbed)
    return scrubbed


def parse_pid(stdout: str) -> Optional[str]:
    """Extract the first numeric PID from `adb shell pidof <package>` output."""
    for token in stdout.strip().split():
        if _PID_RE.match(token):
            return token
    return None


def build_adb_prefix(adb_bin: str = "adb", device: Optional[str] = None) -> list[str]:
    """Build the base `adb [-s <serial>]` command prefix."""
    cmd = [adb_bin]
    if device:
        cmd.extend(["-s", device])
    return cmd


def build_pidof_command(
    package: str = DEFAULT_PACKAGE,
    device: Optional[str] = None,
    adb_bin: str = "adb",
) -> list[str]:
    """Build the read-only `adb shell pidof <package>` command."""
    return build_adb_prefix(adb_bin=adb_bin, device=device) + [
        "shell",
        "pidof",
        package,
    ]


def build_logcat_command(
    *,
    device: Optional[str] = None,
    lines: Optional[int] = DEFAULT_LINES,
    since: Optional[str] = None,
    tags: Optional[Sequence[str]] = None,
    pid: Optional[str] = None,
    adb_bin: str = "adb",
) -> list[str]:
    """Build a read-only `adb logcat -d ...` command."""
    cmd = build_adb_prefix(adb_bin=adb_bin, device=device) + ["logcat", "-d"]
    if pid:
        cmd.extend(["--pid", pid])
    if since:
        cmd.extend(["-T", since])
    if lines is not None and lines > 0:
        cmd.extend(["-t", str(lines)])
    if tags:
        for tag in tags:
            cleaned = tag.strip()
            if cleaned:
                spec = cleaned if ":" in cleaned else f"{cleaned}:V"
                cmd.append(spec)
        cmd.append("*:S")
    return cmd


def filter_lines_for_package(text: str, package: str) -> str:
    """Keep lines mentioning `package` if present, without altering Unicode."""
    lines = text.splitlines(keepends=True)
    matched = [line for line in lines if package in line]
    return "".join(matched)


def format_command(cmd: Sequence[str]) -> str:
    """Format a command list cleanly for display in dry-run / hints."""
    parts: list[str] = []
    for part in cmd:
        if any(ch.isspace() for ch in part) or '"' in part:
            escaped = part.replace('"', '\\"')
            parts.append(f'"{escaped}"')
        else:
            parts.append(part)
    return " ".join(parts)


def explain_adb_error(stderr: str) -> str:
    """Translate common ADB failures into clear, Windows-friendly messages."""
    lower = stderr.lower()
    if "no devices/emulators found" in lower:
        return (
            "No Android device detected by ADB.\n"
            "Check that your Xiaomi Civi 2 is connected via USB (with USB debugging enabled) "
            "or wireless ADB (`adb connect <ip>:<port>`), then verify with `adb devices`."
        )
    if "unauthorized" in lower:
        return (
            "Android device is unauthorized.\n"
            "Unlock your phone and accept the 'Allow USB debugging' prompt, "
            "then run `adb devices` again."
        )
    if "offline" in lower:
        return (
            "Android device is reported offline.\n"
            "Reconnect the USB cable or run `adb kill-server && adb start-server`."
        )
    if "more than one device" in lower:
        return (
            "Multiple Android devices/emulators are connected.\n"
            "Pass `--device <serial>` (see serials with `adb devices`)."
        )
    detail = stderr.strip()
    return f"ADB command failed: {detail}" if detail else "ADB command failed with no output."


def _missing_adb_message(adb_bin: str) -> str:
    return (
        f"Could not find `{adb_bin}` on PATH.\n"
        "On Windows (no Android Studio needed), install Android SDK Platform-Tools, "
        "add the folder containing adb.exe to PATH, or pass `--adb <path-to-adb.exe>`."
    )


def _run_subprocess(cmd: list[str]) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        cmd,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=DEFAULT_ADB_TIMEOUT_SEC,
        check=False,
    )


def write_utf8_output(path: Path, content: str) -> None:
    """Write redacted UTF-8 log output to `path`, creating parent folders."""
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8", newline="\n")


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="pull-logs.py",
        description=(
            "Read-only ADB logcat puller for Project_Waifu_Android with automatic "
            "secret redaction and UTF-8 (Burmese-safe) output."
        ),
    )
    parser.add_argument(
        "--package",
        default=DEFAULT_PACKAGE,
        help=(
            f"Android package name to filter (default: {DEFAULT_PACKAGE}; "
            "use com.phoesai.waifuagent.dev for devInstall debug builds)."
        ),
    )
    parser.add_argument(
        "--device",
        default=None,
        help="ADB device serial (optional; required if multiple devices are attached).",
    )
    parser.add_argument(
        "--lines",
        type=int,
        default=None,
        help=(
            f"Number of most recent log lines to dump with -d -t N "
            f"(default: {DEFAULT_LINES} when --since is not set; 0 omits -t)."
        ),
    )
    parser.add_argument(
        "--since",
        default=None,
        help="Dump logs since timestamp passed to logcat -T (e.g. '12-30 16:00:00.000').",
    )
    parser.add_argument(
        "--tag",
        action="append",
        dest="tags",
        default=None,
        help="Filter to a specific logcat tag (repeatable, e.g. --tag WaifuAgent).",
    )
    parser.add_argument(
        "--pid-only",
        action="store_true",
        help="Resolve live PID via `adb shell pidof <package>` and filter with --pid.",
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=None,
        help="Write redacted UTF-8 logs to this file path instead of stdout.",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Print the exact read-only adb command(s) without running ADB.",
    )
    parser.add_argument(
        "--clear-hint",
        action="store_true",
        help="Print the manual command to clear logcat on device (never clears automatically).",
    )
    parser.add_argument(
        "--adb",
        default="adb",
        help="Path to adb executable (default: adb).",
    )
    return parser


def main(
    argv: Optional[Sequence[str]] = None,
    runner: Callable[[list[str]], subprocess.CompletedProcess[str]] = _run_subprocess,
) -> int:
    _configure_utf8_streams()
    parser = build_parser()
    args = parser.parse_args(argv)

    if args.lines is not None and args.lines < 0:
        print("Error: --lines must be 0 or a positive integer.", file=sys.stderr)
        return 2

    effective_lines: Optional[int]
    if args.lines is not None:
        effective_lines = args.lines
    elif args.since:
        effective_lines = None
    else:
        effective_lines = DEFAULT_LINES

    if args.clear_hint:
        clear_cmd = build_adb_prefix(adb_bin=args.adb, device=args.device) + [
            "logcat",
            "-c",
        ]
        print(
            "Manual clear hint (not executed): " + format_command(clear_cmd),
            file=sys.stderr,
        )

    if args.dry_run:
        if args.pid_only:
            pidof_cmd = build_pidof_command(
                package=args.package, device=args.device, adb_bin=args.adb
            )
            print("PID lookup: " + format_command(pidof_cmd))
            logcat_cmd = build_logcat_command(
                device=args.device,
                lines=effective_lines,
                since=args.since,
                tags=args.tags,
                pid="<PID>",
                adb_bin=args.adb,
            )
        else:
            logcat_cmd = build_logcat_command(
                device=args.device,
                lines=effective_lines,
                since=args.since,
                tags=args.tags,
                adb_bin=args.adb,
            )
        print("Logcat cmd: " + format_command(logcat_cmd))
        return 0

    resolved_pid: Optional[str] = None
    if args.pid_only:
        pidof_cmd = build_pidof_command(
            package=args.package, device=args.device, adb_bin=args.adb
        )
        try:
            pid_proc = runner(pidof_cmd)
        except FileNotFoundError:
            print(_missing_adb_message(args.adb), file=sys.stderr)
            return 2
        except subprocess.TimeoutExpired:
            print("ADB timed out while checking app PID.", file=sys.stderr)
            return 1

        if pid_proc.returncode != 0:
            err_text = (pid_proc.stderr or "").strip()
            if any(
                hint in err_text.lower()
                for hint in (
                    "no devices/emulators found",
                    "unauthorized",
                    "offline",
                    "more than one device",
                )
            ):
                print(explain_adb_error(err_text), file=sys.stderr)
                return 1
            print(
                f"App '{args.package}' is not currently running (no PID found). "
                "Launch the app on your device and try again, or drop --pid-only.",
                file=sys.stderr,
            )
            return 1

        resolved_pid = parse_pid(pid_proc.stdout or "")
        if not resolved_pid:
            print(
                f"App '{args.package}' is not currently running (empty PID output). "
                "Launch the app on your device and try again, or drop --pid-only.",
                file=sys.stderr,
            )
            return 1

    logcat_cmd = build_logcat_command(
        device=args.device,
        lines=effective_lines,
        since=args.since,
        tags=args.tags,
        pid=resolved_pid,
        adb_bin=args.adb,
    )

    try:
        proc = runner(logcat_cmd)
    except FileNotFoundError:
        print(_missing_adb_message(args.adb), file=sys.stderr)
        return 2
    except subprocess.TimeoutExpired:
        print("ADB timed out while pulling logcat.", file=sys.stderr)
        return 1

    if proc.returncode != 0:
        print(explain_adb_error(proc.stderr or ""), file=sys.stderr)
        return 1

    raw_output = proc.stdout or ""
    if not args.pid_only and not args.tags:
        filtered = filter_lines_for_package(raw_output, args.package)
        output_text = filtered if filtered else raw_output
    else:
        output_text = raw_output

    redacted = redact_secrets(output_text)

    if args.output is not None:
        try:
            write_utf8_output(args.output, redacted)
        except OSError as exc:
            print(f"Failed to write output file '{args.output}': {exc}", file=sys.stderr)
            return 1
        stamp = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
        print(f"Saved redacted UTF-8 logs to {args.output} ({stamp}).")
    else:
        sys.stdout.write(redacted)
        if redacted and not redacted.endswith("\n"):
            sys.stdout.write("\n")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
