from __future__ import annotations

import copy
from email.parser import BytesParser
from email.policy import default
import hashlib
from http.server import BaseHTTPRequestHandler, HTTPServer
import io
import json
from pathlib import Path
import sys
import subprocess
import threading
import unittest
from unittest import mock
import zipfile

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))

import sync_bbsmc_release as sync  # noqa: E402


def mrpack(version: str = "0.3.41", dependencies: dict | None = None) -> bytes:
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w") as archive:
        archive.writestr("modrinth.index.json", json.dumps({
            "game": "minecraft", "versionId": version,
            "dependencies": {"minecraft": "1.21.1", "neoforge": "21.1.267"} if dependencies is None else dependencies,
        }))
    return buffer.getvalue()


class BbsmcSyncTest(unittest.TestCase):
    def test_native_release_uses_mrpack_loader_and_game_version(self) -> None:
        tag = "0.4.0"
        filename = f"DimensionWorks-{tag}.mrpack"
        release = dict(self.release, tag_name=f"v{tag}")
        dependencies = {"minecraft": "1.21.1", "neoforge": "21.1.267"}
        metadata = sync.version_metadata(release, "doVGSZq0", {filename: mrpack(tag, dependencies)})
        self.assertEqual(metadata["loaders"], ["neoforge"])
        self.assertEqual(metadata["game_versions"], ["1.21.1"])
        with self.assertRaisesRegex(ValueError, "Minecraft 1.21.1 / NeoForge"):
            sync.version_metadata(release, "doVGSZq0", {filename: mrpack(tag, {"minecraft": "1.20.1", "legacy_loader": "1"})})

    def setUp(self) -> None:
        self.filename = "DimensionWorks-0.3.41.mrpack"
        self.files = {
            self.filename: mrpack(),
            "DimensionWorks-0.3.41-update-manifest.zip": sync.zip_attachment(
                "DimensionWorks-0.3.41-update-manifest.tsv", b"# client manifest",
            ),
            "DimensionWorks-Server-0.3.41-update-manifest.zip": sync.zip_attachment(
                "DimensionWorks-Server-0.3.41-update-manifest.tsv", b"# server manifest",
            ),
            "DimensionWorks-Server-0.3.41-delta.zip": b"server-delta",
            "update-dimensionworks-server-windows-amd64.zip": sync.zip_attachment(
                "update-dimensionworks-server-windows-amd64.exe", b"windows-server-updater",
                executable=True,
            ),
            "update-dimensionworks-server-linux-amd64.zip": sync.zip_attachment(
                "update-dimensionworks-server-linux-amd64.update", b"linux-server-updater",
                executable=True,
            ),
            "update-dimensionworks-server-macos-arm64.zip": sync.zip_attachment(
                "update-dimensionworks-server-macos-arm64.update", b"macos-server-updater",
                executable=True,
            ),
        }
        self.release_files = {
            self.filename: self.files[self.filename],
            "DimensionWorks-0.3.41-update-manifest.tsv": b"# client manifest",
            "DimensionWorks-Server-0.3.41-update-manifest.tsv": b"# server manifest",
            "DimensionWorks-Server-0.3.41-delta.zip": self.files["DimensionWorks-Server-0.3.41-delta.zip"],
            "update-dimensionworks-server-windows-amd64.exe": b"windows-server-updater",
            "update-dimensionworks-server-linux-amd64.update": b"linux-server-updater",
            "update-dimensionworks-server-macos-arm64.update": b"macos-server-updater",
        }
        release_asset_names = (
            self.filename,
            "DimensionWorks-0.3.41-update-manifest.tsv",
            "DimensionWorks-Server-0.3.41-update-manifest.tsv",
            "DimensionWorks-Server-0.3.41-delta.zip",
            "update-dimensionworks-server-windows-amd64.exe",
            "update-dimensionworks-server-linux-amd64.update",
            "update-dimensionworks-server-macos-arm64.update",
        )
        self.release = {
            "id": 41, "tag_name": "v0.3.41", "draft": False, "prerelease": False,
            "name": "DimensionWorks 0.3.41",
            "body": "第一行更新日志\n\nfix(release): 保留换行与中文\n",
            "assets": [
                {"name": asset_name, "state": "uploaded", "size": len(self.release_file(asset_name))}
                for asset_name in release_asset_names
            ] + [{"name": "SHA256SUMS", "state": "uploaded"}],
        }
        self.metadata = sync.version_metadata(self.release, "doVGSZq0", self.files)
        self.uploaded = {
            "id": "new-version", "project_id": "doVGSZq0", "status": "listed",
            "version_number": "0.3.41", "changelog": self.release["body"],
            "files": [{
                "filename": filename, "primary": filename == self.filename,
                "hashes": {"sha512": hashlib.sha512(data).hexdigest()},
            } for filename, data in self.files.items()],
        }

    def run_sync(self, **kwargs: object) -> str:
        return sync.sync_release("szx-jn/DimensionWorks", "v0.3.41", "doVGSZq0", "token", **kwargs)

    def release_file(self, asset_name: str) -> bytes:
        return self.release_files[asset_name]

    def downloads(self):
        return mock.patch.object(
            sync, "download_asset",
            side_effect=lambda repo, tag, asset: self.release_file(asset["name"]),
        )

    def test_only_latest_non_draft_non_prerelease_can_reach_bbsmc(self) -> None:
        for changes in ({"draft": True}, {"prerelease": True}, {"id": 42}):
            with (
                self.subTest(changes=changes),
                mock.patch.object(sync, "github_json", side_effect=[self.release, dict(self.release, **changes)]),
                mock.patch.object(sync, "download_asset") as download,
                mock.patch.object(sync, "bbsmc_json") as bbsmc,
            ):
                self.assertIn("SKIP", self.run_sync())
            download.assert_not_called()
            bbsmc.assert_not_called()
        for flag in ("draft", "prerelease"):
            with (
                self.subTest(flag=flag),
                mock.patch.object(sync, "github_json", return_value=dict(self.release, **{flag: True})),
                mock.patch.object(sync, "bbsmc_json") as bbsmc,
            ):
                self.assertIn("SKIP", self.run_sync())
            bbsmc.assert_not_called()

    def test_uploads_client_delta_and_three_server_updaters_with_exact_release_body(self) -> None:
        initial = dict(self.uploaded, files=self.uploaded["files"][:1])
        with (
            mock.patch.object(sync, "github_json", return_value=self.release),
            self.downloads() as download,
            mock.patch.object(sync, "bbsmc_json", side_effect=[[], self.uploaded]) as bbsmc,
            mock.patch.object(sync, "upload_files", side_effect=[initial] + [None] * (len(self.files) - 1)) as upload,
        ):
            self.assertIn("BBSMC OK", self.run_sync())
        self.assertEqual(download.call_args_list, [
            mock.call("szx-jn/DimensionWorks", "v0.3.41", asset)
            for asset in self.release["assets"][:7]
        ])
        for archive_name, entry_name, payload in (
            ("update-dimensionworks-server-windows-amd64.zip",
             "update-dimensionworks-server-windows-amd64.exe", b"windows-server-updater"),
            ("update-dimensionworks-server-linux-amd64.zip",
             "update-dimensionworks-server-linux-amd64.update", b"linux-server-updater"),
            ("update-dimensionworks-server-macos-arm64.zip",
             "update-dimensionworks-server-macos-arm64.update", b"macos-server-updater"),
        ):
            with zipfile.ZipFile(io.BytesIO(self.files[archive_name])) as archive:
                self.assertEqual(archive.namelist(), [entry_name])
                self.assertEqual(archive.read(entry_name), payload)
                self.assertEqual((archive.getinfo(entry_name).external_attr >> 16) & 0o777, 0o755)
        self.assertEqual(bbsmc.call_args_list, [
            mock.call("project/doVGSZq0/version", "token"),
            mock.call("version/new-version", "token"),
        ])
        server_updaters = list(self.files)[1:]
        self.assertEqual(upload.call_args_list, [
            mock.call(dict(self.metadata, file_parts=[self.filename]),
                      {self.filename: self.files[self.filename]}, "token"),
            *[
                mock.call(self.metadata, {name: self.files[name]}, "token", version_id="new-version")
                for name in sorted(server_updaters, key=lambda name: len(self.files[name]))
            ],
        ])
        self.assertEqual(self.metadata["file_parts"], list(self.files))
        self.assertEqual(self.metadata["primary_file"], self.filename)
        self.assertEqual(self.metadata["changelog"], self.release["body"])

    def test_latest_changed_during_download_does_not_upload(self) -> None:
        with (
            mock.patch.object(sync, "github_json", side_effect=[
                self.release, self.release, dict(self.release, id=42, tag_name="v0.3.42"),
            ]),
            self.downloads(),
            mock.patch.object(sync, "bbsmc_json", return_value=[]),
            mock.patch.object(sync, "upload_files") as upload,
        ):
            self.assertIn("SKIP", self.run_sync())
        upload.assert_not_called()

    def test_repeated_job_skips_matching_four_files_and_refuses_conflict(self) -> None:
        self.assertTrue(sync.already_synced([self.uploaded], self.metadata, self.files))
        for change in ("changelog", "hash", "status", "primary", "extra", "duplicate"):
            version = copy.deepcopy(self.uploaded)
            if change == "changelog":
                version["changelog"] = "其他日志"
            elif change == "status":
                version["status"] = "draft"
            elif change == "hash":
                version["files"][1]["hashes"]["sha512"] = "other-file-hash"
            elif change == "primary":
                version["files"][1]["primary"] = True
            elif change == "extra":
                version["files"].append(dict(version["files"][1], filename="unexpected.zip"))
            else:
                version["files"].append(version["files"][0])
            with self.subTest(change=change), self.assertRaisesRegex(ValueError, "不覆盖"):
                sync.already_synced([version], self.metadata, self.files)
        with (
            mock.patch.object(sync, "github_json", return_value=self.release),
            self.downloads(),
            mock.patch.object(sync, "bbsmc_json", return_value=[self.uploaded]),
            mock.patch.object(sync, "upload_files") as upload,
        ):
            self.assertIn("无需重复上传", self.run_sync())
        upload.assert_not_called()

    def test_existing_mrpack_gets_only_missing_server_updaters_and_is_read_back(self) -> None:
        existing = dict(self.uploaded, files=self.uploaded["files"][:1])
        with (
            mock.patch.object(sync, "github_json", return_value=self.release),
            self.downloads(),
            mock.patch.object(sync, "bbsmc_json", side_effect=[[existing], self.uploaded]) as bbsmc,
            mock.patch.object(sync, "upload_files", return_value=None) as upload,
        ):
            self.assertIn("BBSMC OK", self.run_sync())
        self.assertEqual(upload.call_args_list, [
            mock.call(self.metadata, {name: self.files[name]}, "token", version_id="new-version")
            for name in sorted(list(self.files)[1:], key=lambda name: len(self.files[name]))
        ])
        self.assertEqual(bbsmc.call_args_list[-1], mock.call("version/new-version", "token"))

    def test_attachment_timeout_is_not_retried_and_next_run_resumes_remaining_file(self) -> None:
        initial = dict(self.uploaded, files=self.uploaded["files"][:1])
        missing_name = sorted(list(self.files)[1:], key=lambda name: len(self.files[name]))[0]
        with (
            mock.patch.object(sync, "github_json", return_value=self.release),
            self.downloads(),
            mock.patch.object(sync, "bbsmc_json", return_value=[initial]),
            mock.patch.object(sync, "upload_files", side_effect=[
                None,
                RuntimeError("BBSMC POST version/new-version/file: The read operation timed out"),
            ]) as upload,
            self.assertRaisesRegex(RuntimeError, "read operation timed out"),
        ):
            self.run_sync()
        self.assertEqual(upload.call_count, 2)
        partial = dict(self.uploaded, files=[
            file for file in self.uploaded["files"] if file["filename"] != missing_name
        ])
        self.assertEqual({file["filename"] for file in partial["files"]},
                         set(self.files) - {missing_name})
        with (
            mock.patch.object(sync, "github_json", return_value=self.release),
            self.downloads(),
            mock.patch.object(sync, "bbsmc_json", side_effect=[[partial], self.uploaded]),
            mock.patch.object(sync, "upload_files", return_value=None) as upload,
        ):
            self.assertIn("BBSMC OK", self.run_sync())
        upload.assert_called_once_with(
            self.metadata, {missing_name: self.files[missing_name]}, "token", version_id="new-version",
        )

    def test_latest_changed_between_attachments_stops_remaining_upload(self) -> None:
        initial = dict(self.uploaded, files=self.uploaded["files"][:1])
        with (
            mock.patch.object(sync, "github_json", side_effect=[
                self.release, self.release, self.release, self.release,
                dict(self.release, id=42, tag_name="v0.3.42"),
            ]),
            self.downloads(),
            mock.patch.object(sync, "bbsmc_json", return_value=[]),
            mock.patch.object(sync, "upload_files", side_effect=[initial, None]) as upload,
        ):
            self.assertIn("SKIP", self.run_sync())
        self.assertEqual(upload.call_count, 2)
        self.assertEqual(list(upload.call_args.args[1]), [sorted(list(self.files)[1:], key=lambda name: len(self.files[name]))[0]])

    def curl_response(self, command: list[str], **kwargs: object) -> subprocess.CompletedProcess:
        body = b"" if self.curl_status == 204 else json.dumps(self.uploaded).encode()
        Path(command[command.index("--output") + 1]).write_bytes(body)
        return subprocess.CompletedProcess(command, self.curl_returncode, json.dumps({
            "http_code": self.curl_status, "http_version": "2", "size_upload": 0,
            "time_starttransfer": 0.1, "time_total": 0.2,
        }), "Operation timed out" if self.curl_returncode == 28 else "")

    def test_network_timeout_reports_request_method_and_endpoint(self) -> None:
        self.curl_status = 0
        self.curl_returncode = 28
        for endpoint, data, method in (
            ("project/doVGSZq0/version", None, "GET"),
            ("version/new-version/file", b"payload", "POST"),
        ):
            with (
                self.subTest(method=method),
                mock.patch.object(sync.subprocess, "run", side_effect=self.curl_response) as run,
                self.assertRaisesRegex(RuntimeError, f"BBSMC {method} {endpoint} HTTP 0: Operation timed out"),
            ):
                sync.bbsmc_json(endpoint, "token", data=data)
            run.assert_called_once()

    def test_partial_completion_only_adds_remaining_asset_and_dry_run_cannot_write(self) -> None:
        existing = dict(self.uploaded, files=self.uploaded["files"][:4])
        with (
            mock.patch.object(sync, "github_json", return_value=self.release),
            self.downloads(),
            mock.patch.object(sync, "bbsmc_json", side_effect=[[existing], self.uploaded]),
            mock.patch.object(sync, "upload_files", return_value=None) as upload,
        ):
            self.assertIn("BBSMC OK", self.run_sync())
        missing_names = set(self.files) - {file["filename"] for file in existing["files"]}
        self.assertEqual(upload.call_count, len(missing_names))
        ordered_missing = sorted(
            (name for name in self.files if name in missing_names),
            key=lambda name: len(self.files[name]),
        )
        self.assertEqual(
            [call.args[1] for call in upload.call_args_list],
            [{name: self.files[name]} for name in ordered_missing],
        )
        for call in upload.call_args_list:
            self.assertEqual(call.args[0], self.metadata)
            self.assertEqual(call.args[2], "token")
            self.assertEqual(call.kwargs, {"version_id": "new-version"})
        with (
            mock.patch.object(sync, "github_json", return_value=self.release),
            self.downloads(),
            mock.patch.object(sync, "bbsmc_json", return_value=[existing]),
            mock.patch.object(sync, "upload_files") as upload,
        ):
            self.assertIn("DRY-RUN OK", self.run_sync(dry_run=True))
        upload.assert_not_called()

    def test_missing_asset_empty_log_wrong_pack_version_or_missing_token_refuses_upload(self) -> None:
        for case in ("client", "delta", "windows", "linux", "macos", "body", "version", "token"):
            release = copy.deepcopy(self.release)
            if case in ("client", "delta", "windows", "linux", "macos"):
                release["assets"].pop(("client", "delta", "windows", "linux", "macos").index(case))
            elif case == "body":
                release["body"] = " \n"
            elif case == "version":
                self.files[self.filename] = mrpack("0.3.40")
                self.release_files[self.filename] = self.files[self.filename]
            with (
                self.subTest(case=case),
                mock.patch.object(sync, "github_json", return_value=release),
                self.downloads(),
                mock.patch.object(sync, "upload_files") as upload,
                self.assertRaises(ValueError),
            ):
                sync.sync_release("repo", "v0.3.41", "doVGSZq0", "" if case == "token" else "token")
            upload.assert_not_called()
        self.files[self.filename] = mrpack()

    def test_multipart_creation_and_append_preserve_all_bytes_and_handle_204(self) -> None:
        for append in (False, True):
            captured = []
            self.curl_status = 204 if append else 201
            self.curl_returncode = 0

            def run_curl(command: list[str], **kwargs: object) -> subprocess.CompletedProcess:
                captured.append((command, kwargs["input"],
                                 Path(command[command.index("--data-binary") + 1][1:]).read_bytes()))
                return self.curl_response(command, **kwargs)

            with self.subTest(append=append), mock.patch.object(sync.subprocess, "run", side_effect=run_curl):
                result = sync.upload_files(
                    self.metadata, self.files, "test-token", version_id="new-version" if append else None,
                )
                self.assertEqual(result, None if append else self.uploaded)
            command, config, body = captured[0]
            suffix = "version/new-version/file" if append else "version"
            self.assertIn(f"https://api.bbsmc.net/v2/{suffix}", command)
            self.assertEqual(command[command.index("--max-time") + 1], "600")
            self.assertEqual(command[command.index("--config") + 1], "-")
            self.assertNotIn("test-token", " ".join(command))
            headers = [json.loads(line.removeprefix("header = ")) for line in config.splitlines()]
            self.assertIn("Authorization: Bearer test-token", headers)
            content_type = next(header for header in headers if header.startswith("Content-Type:"))
            message = BytesParser(policy=default).parsebytes(
                f"{content_type}\r\nMIME-Version: 1.0\r\n\r\n".encode() + body,
            )
            parts = list(message.iter_parts())
            self.assertEqual(len(parts), 1 + len(self.files))
            self.assertEqual(parts[0].get_param("name", header="content-disposition"), "data")
            self.assertEqual(json.loads(parts[0].get_payload(decode=True)), {} if append else self.metadata)
            self.assertEqual(
                {part.get_filename(): part.get_payload(decode=True) for part in parts[1:]}, self.files,
            )

    def test_real_curl_transmits_binary_multipart_and_reads_get_and_204(self) -> None:
        captured = []

        class Handler(BaseHTTPRequestHandler):
            def do_GET(handler) -> None:
                handler.send_response(200)
                handler.end_headers()
                handler.wfile.write(b'[{"id":"version"}]')

            def do_POST(handler) -> None:
                data = handler.rfile.read(int(handler.headers["Content-Length"]))
                captured.append((handler.path, dict(handler.headers), data))
                handler.send_response(204)
                handler.end_headers()

            def log_message(handler, *args: object) -> None:
                pass

        with HTTPServer(("127.0.0.1", 0), Handler) as server:
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            try:
                with mock.patch.object(sync, "BBSMC_API", f"http://127.0.0.1:{server.server_port}/v2"):
                    self.assertEqual(sync.bbsmc_json("version", "test-token"), [{"id": "version"}])
                    binary = bytes(range(256)) * 4096 + b"\r\n\x00\xff"
                    self.assertIsNone(sync.upload_files(
                        self.metadata, {"server.zip": binary}, "test-token", version_id="version",
                    ))
            finally:
                server.shutdown()
                thread.join()
        path, headers, data = captured[0]
        self.assertEqual(path, "/v2/version/version/file")
        self.assertEqual(headers["Authorization"], "Bearer test-token")
        message = BytesParser(policy=default).parsebytes(
            f"Content-Type: {headers['Content-Type']}\r\nMIME-Version: 1.0\r\n\r\n".encode() + data,
        )
        self.assertEqual(list(message.iter_parts())[1].get_payload(decode=True), binary)


if __name__ == "__main__":
    unittest.main()
