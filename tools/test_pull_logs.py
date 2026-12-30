#!/usr/bin/env python3
"""Unit tests for tools/pull-logs.py (stdlib unittest only)."""

from __future__ import annotations

import importlib.util
import io
from pathlib import Path
import subprocess
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout


def _load_pull_logs_module():
    script_path = Path(__file__).with_name("pull-logs.py")
    spec = importlib.util.spec_from_file_location("pull_logs", script_path)
    assert spec is not None and spec.loader is not None
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


pull_logs = _load_pull_logs_module()


class TestPullLogsCommands(unittest.TestCase):
    def test_default_logcat_command(self) -> None:
        cmd = pull_logs.build_logcat_command()
        self.assertEqual(cmd, ["adb", "logcat", "-d", "-t", "500"])

    def test_device_lines_since_and_tags(self) -> None:
        cmd = pull_logs.build_logcat_command(
            device="192.168.1.42:5555",
            lines=200,
            since="12-30 16:00:00.000",
            tags=["WaifuAgent", "OkHttp:D"],
            pid="12345",
        )
        self.assertEqual(
            cmd,
            [
                "adb",
                "-s",
                "192.168.1.42:5555",
                "logcat",
                "-d",
                "--pid",
                "12345",
                "-T",
                "12-30 16:00:00.000",
                "-t",
                "200",
                "WaifuAgent:V",
                "OkHttp:D",
                "*:S",
            ],
        )

    def test_pidof_command_default_and_override(self) -> None:
        self.assertEqual(
            pull_logs.build_pidof_command(),
            ["adb", "shell", "pidof", "com.phoesai.waifuagent"],
        )
        self.assertEqual(
            pull_logs.build_pidof_command(
                package="com.phoesai.waifuagent.dev", device="SER123"
            ),
            ["adb", "-s", "SER123", "shell", "pidof", "com.phoesai.waifuagent.dev"],
        )

    def test_parse_pid(self) -> None:
        self.assertEqual(pull_logs.parse_pid("24680\n"), "24680")
        self.assertEqual(pull_logs.parse_pid("111 222\n"), "111")
        self.assertIsNone(pull_logs.parse_pid(""))
        self.assertIsNone(pull_logs.parse_pid("pidof: unknown\n"))


class TestSecretRedaction(unittest.TestCase):
    def test_redacts_common_keys_and_preserves_burmese(self) -> None:
        raw = (
            "မင်္ဂလာပါ WaifuAgent key=AIzaSyDummyKey1234567890abcdef\n"
            "groq=gsk_DummyGroqToken1234567890\n"
            "or=sk-or-v1-1234567890abcdef123456\n"
            "openai=sk-1234567890abcdef123456\n"
            "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.dummy.sig\n"
            "GET https://example.com/api?key=abc123&token=xyz789&auth=sec000\n"
        )
        scrubbed = pull_logs.redact_secrets(raw)

        self.assertIn("မင်္ဂလာပါ WaifuAgent", scrubbed)
        self.assertIn("[REDACTED_GOOGLE_KEY]", scrubbed)
        self.assertIn("[REDACTED_GROQ_KEY]", scrubbed)
        self.assertIn("[REDACTED_OPENROUTER_KEY]", scrubbed)
        self.assertIn("[REDACTED_API_KEY]", scrubbed)
        self.assertIn("Bearer [REDACTED]", scrubbed)
        self.assertIn("?key=[REDACTED]&token=[REDACTED]&auth=[REDACTED]", scrubbed)

        for secret in (
            "AIzaSyDummyKey1234567890abcdef",
            "gsk_DummyGroqToken1234567890",
            "sk-or-v1-1234567890abcdef123456",
            "sk-1234567890abcdef123456",
            "eyJhbGciOiJIUzI1NiJ9.dummy.sig",
            "abc123",
            "xyz789",
            "sec000",
        ):
            self.assertNotIn(secret, scrubbed)


class TestPullLogsMain(unittest.TestCase):
    def test_dry_run_does_not_invoke_adb(self) -> None:
        called = False

        def fail_runner(cmd: list[str]) -> subprocess.CompletedProcess[str]:
            nonlocal called
            called = True
            raise AssertionError(f"Should not execute: {cmd}")

        out = io.StringIO()
        err = io.StringIO()
        with redirect_stdout(out), redirect_stderr(err):
            code = pull_logs.main(
                ["--dry-run", "--pid-only", "--device", "civi2", "--clear-hint"],
                runner=fail_runner,
            )

        self.assertEqual(code, 0)
        self.assertFalse(called)
        self.assertIn("adb -s civi2 shell pidof com.phoesai.waifuagent", out.getvalue())
        self.assertIn("adb -s civi2 logcat -d --pid <PID> -t 500", out.getvalue())
        self.assertIn("adb -s civi2 logcat -c", err.getvalue())

    def test_missing_adb_returns_friendly_error(self) -> None:
        def missing_runner(cmd: list[str]) -> subprocess.CompletedProcess[str]:
            raise FileNotFoundError("adb not found")

        err = io.StringIO()
        with redirect_stderr(err):
            code = pull_logs.main([], runner=missing_runner)

        self.assertEqual(code, 2)
        self.assertIn("Platform-Tools", err.getvalue())

    def test_no_device_returns_friendly_error(self) -> None:
        def no_device_runner(cmd: list[str]) -> subprocess.CompletedProcess[str]:
            return subprocess.CompletedProcess(
                cmd, 1, stdout="", stderr="error: no devices/emulators found\n"
            )

        err = io.StringIO()
        with redirect_stderr(err):
            code = pull_logs.main([], runner=no_device_runner)

        self.assertEqual(code, 1)
        self.assertIn("Xiaomi Civi 2", err.getvalue())

    def test_pid_only_when_app_not_running(self) -> None:
        def not_running_runner(cmd: list[str]) -> subprocess.CompletedProcess[str]:
            return subprocess.CompletedProcess(cmd, 1, stdout="", stderr="")

        err = io.StringIO()
        with redirect_stderr(err):
            code = pull_logs.main(["--pid-only"], runner=not_running_runner)

        self.assertEqual(code, 1)
        self.assertIn("not currently running", err.getvalue())

    def test_pid_only_and_utf8_output_file(self) -> None:
        calls: list[list[str]] = []

        def ok_runner(cmd: list[str]) -> subprocess.CompletedProcess[str]:
            calls.append(cmd)
            if "pidof" in cmd:
                return subprocess.CompletedProcess(cmd, 0, stdout="9876\n", stderr="")
            return subprocess.CompletedProcess(
                cmd,
                0,
                stdout="I/Waifu: စမ်းသပ်မှု key=AIzaSySecretValue1234567890\n",
                stderr="",
            )

        with tempfile.TemporaryDirectory() as tmpdir:
            out_path = Path(tmpdir) / "logs" / "waifu.txt"
            out = io.StringIO()
            with redirect_stdout(out):
                code = pull_logs.main(
                    [
                        "--pid-only",
                        "--package",
                        "com.phoesai.waifuagent.dev",
                        "--output",
                        str(out_path),
                    ],
                    runner=ok_runner,
                )

            self.assertEqual(code, 0)
            self.assertEqual(
                calls[0], ["adb", "shell", "pidof", "com.phoesai.waifuagent.dev"]
            )
            self.assertEqual(
                calls[1], ["adb", "logcat", "-d", "--pid", "9876", "-t", "500"]
            )
            saved = out_path.read_text(encoding="utf-8")
            self.assertIn("စမ်းသပ်မှု", saved)
            self.assertIn("[REDACTED_GOOGLE_KEY]", saved)
            self.assertNotIn("AIzaSySecretValue1234567890", saved)


if __name__ == "__main__":
    unittest.main()
