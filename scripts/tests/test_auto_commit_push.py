import errno
import io
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / ".codex" / "hooks"))

import auto_commit_push


class DirectoryLockFallbackTest(unittest.TestCase):
    def test_unsupported_flock_uses_atomic_directory_lock(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            lock_file = Path(directory) / "codex-auto-commit-push.lock"
            with (
                patch.object(auto_commit_push, "git_path", return_value=lock_file),
                patch.object(
                    auto_commit_push.fcntl,
                    "flock",
                    side_effect=OSError(errno.ENOSYS, "Function not implemented"),
                ),
            ):
                lock = auto_commit_push.acquire_lock(Path(directory))
                self.assertTrue((lock_file.with_name(lock_file.name + ".d") / "owner").is_file())
                with self.assertRaisesRegex(
                    auto_commit_push.HookFailure, "另一个自动提交正在进行中"
                ):
                    auto_commit_push.acquire_lock(Path(directory))
                auto_commit_push.release_lock(lock)

            self.assertFalse(lock_file.with_name(lock_file.name + ".d").exists())

    def test_stop_turn_commits_and_requests_push_with_fallback_lock(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            repo = Path(directory)
            subprocess.run(
                ["git", "init", "-b", "hook-test"],
                cwd=repo,
                check=True,
                capture_output=True,
            )
            subprocess.run(["git", "config", "user.name", "Hook Test"], cwd=repo, check=True)
            subprocess.run(
                ["git", "config", "user.email", "hook-test@example.invalid"], cwd=repo, check=True
            )
            subprocess.run(
                ["git", "remote", "add", "origin", "https://example.invalid/repo.git"],
                cwd=repo,
                check=True,
            )
            (repo / "tracked.txt").write_text("before\n", encoding="utf-8")
            subprocess.run(["git", "add", "tracked.txt"], cwd=repo, check=True)
            subprocess.run(
                ["git", "commit", "-m", "test(seed): initialize"],
                cwd=repo,
                check=True,
                capture_output=True,
            )
            (repo / "tracked.txt").write_text("after\n", encoding="utf-8")

            event = {"hook_event_name": "Stop", "cwd": str(repo), "stop_hook_active": False}
            with (
                patch.object(
                    auto_commit_push.fcntl,
                    "flock",
                    side_effect=OSError(errno.ENOSYS, "unsupported"),
                ),
                patch.object(auto_commit_push, "push_branch") as push_branch,
                patch.object(sys, "stdin", io.StringIO(json.dumps(event))),
                patch.object(sys, "stdout", io.StringIO()) as stdout,
            ):
                self.assertEqual(auto_commit_push.main(), 0)
                self.assertIn("自动提交成功", stdout.getvalue())

            self.assertEqual(
                subprocess.run(
                    ["git", "show", "HEAD:tracked.txt"],
                    cwd=repo,
                    check=True,
                    capture_output=True,
                    text=True,
                ).stdout,
                "after\n",
            )
            push_branch.assert_called_once_with(repo, "hook-test")
            self.assertFalse((repo / ".git" / "codex-auto-commit-push.lock.d").exists())


if __name__ == "__main__":
    unittest.main()
