#!/usr/bin/env python3
"""将 GitHub 最新正式版客户端、三个平台服务端更新器与发行日志同步到 BBSMC。"""

from __future__ import annotations

import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import uuid
import zipfile

BBSMC_API = "https://api.bbsmc.net/v2"


def github_json(repository: str, endpoint: str) -> dict:
    result = subprocess.run(
        ["gh", "api", f"repos/{repository}/{endpoint}"],
        check=True, capture_output=True, text=True,
    )
    return json.loads(result.stdout)


def is_latest_release(repository: str, release: dict) -> bool:
    latest = github_json(repository, "releases/latest")
    return (
        not release["draft"]
        and not release["prerelease"]
        and not latest["draft"]
        and not latest["prerelease"]
        and release["id"] == latest["id"]
        and release["tag_name"] == latest["tag_name"]
    )


def download_asset(repository: str, tag: str, asset: dict) -> bytes:
    with tempfile.TemporaryDirectory(prefix="dimensionworks-bbsmc-") as directory:
        subprocess.run(
            ["gh", "release", "download", tag, "--repo", repository,
             "--pattern", asset["name"], "--dir", directory],
            check=True, capture_output=True, text=True,
        )
        data = (Path(directory) / asset["name"]).read_bytes()
    if len(data) != asset["size"]:
        raise ValueError(f"GitHub {asset['name']} 下载大小与发行资产不一致")
    digest = asset.get("digest")
    if digest and digest != f"sha256:{hashlib.sha256(data).hexdigest()}":
        raise ValueError(f"GitHub {asset['name']} 下载摘要与发行资产不一致")
    return data


def zip_attachment(filename: str, data: bytes, *, executable: bool = False) -> bytes:
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        entry = zipfile.ZipInfo(filename)
        entry.create_system = 3
        entry.compress_type = zipfile.ZIP_DEFLATED
        mode = 0o100755 if executable else 0o100644
        entry.external_attr = (mode & 0xFFFF) << 16
        archive.writestr(entry, data)
    return buffer.getvalue()


def version_metadata(release: dict, project_id: str, files: dict[str, bytes]) -> dict:
    version = release["tag_name"][1:]
    filename = f"DimensionWorks-{version}.mrpack"
    with zipfile.ZipFile(io.BytesIO(files[filename])) as archive:
        index = json.loads(archive.read("modrinth.index.json"))
    if index["game"] != "minecraft" or index["versionId"] != version:
        raise ValueError("MRPack 游戏或版本号与 GitHub 发行版不一致")
    dependencies = index["dependencies"]
    if "neoforge" not in dependencies or dependencies.get("minecraft") != "1.21.1":
        raise ValueError("DimensionWorks MRPack 必须声明 Minecraft 1.21.1 / NeoForge 依赖")
    loaders = ["neoforge"]
    if not isinstance(release["body"], str) or not release["body"].strip():
        raise ValueError("GitHub 发行版更新日志为空，停止同步")
    return {
        "project_id": project_id,
        "version_number": version,
        "name": release["name"],
        "changelog": release["body"],
        "game_versions": [dependencies["minecraft"]],
        "loaders": loaders,
        "version_type": "release",
        "featured": False,
        "status": "listed",
        "dependencies": [],
        "file_parts": list(files),
        "primary_file": filename,
        "disk_only": False,
    }


def bbsmc_json(endpoint: str, token: str, *, data: bytes | None = None,
               content_type: str = "application/json") -> dict | list | None:
    headers = [
        "User-Agent: DimensionWorks-BBSMC-Sync/1.0 (github.com/szx-jn/DimensionWorks)",
        "Accept: application/json",
        f"Content-Type: {content_type}",
    ]
    if token:
        headers.append(f"Authorization: Bearer {token}")
    method = "GET" if data is None else "POST"
    with tempfile.TemporaryDirectory(prefix="dimensionworks-bbsmc-http-") as directory:
        response_path = Path(directory) / "response.json"
        command = [
            "curl", "--disable", "--http2", "--silent", "--show-error", "--fail-with-body",
            "--connect-timeout", "30", "--max-time", "600" if data is not None else "180",
            "--config", "-", "--output", str(response_path),
            "--write-out", "%{json}", f"{BBSMC_API}/{endpoint}",
        ]
        if data is not None:
            body_path = Path(directory) / "request.multipart"
            body_path.write_bytes(data)
            command.extend(["--data-binary", f"@{body_path}"])
        # 令牌只经标准输入传入 curl 配置，不进入进程参数或诊断输出。
        config = "".join(f"header = {json.dumps(header)}\n" for header in headers)
        result = subprocess.run(command, input=config, capture_output=True, text=True)
        stats = json.loads(result.stdout)
        status = stats["http_code"]
        if data is not None:
            print(
                f"BBSMC HTTP: {method} {endpoint} status={status} "
                f"protocol={stats['http_version']} uploaded={stats['size_upload']}/{len(data)} "
                f"response={stats['time_starttransfer']:.3f}s total={stats['time_total']:.3f}s",
                flush=True,
            )
        if result.returncode:
            detail = response_path.read_text() if response_path.exists() else ""
            raise RuntimeError(
                f"BBSMC {method} {endpoint} HTTP {status}: {result.stderr.strip()} {detail}".strip()
            )
        if status == 204:
            return None
        return json.loads(response_path.read_bytes())


def matching_version(versions: list, metadata: dict, files: dict[str, bytes]) -> dict | None:
    matches = [v for v in versions if v["version_number"] == metadata["version_number"]]
    if not matches:
        return None
    if len(matches) == 1:
        version = matches[0]
        existing = {file["filename"]: file for file in version["files"]}
        if (
            version["project_id"] == metadata["project_id"]
            and version["changelog"] == metadata["changelog"]
            and version["status"] == "listed"
            and len(existing) == len(version["files"])
            and metadata["primary_file"] in existing
            and all(
                filename in files
                and file["hashes"].get("sha512") == hashlib.sha512(files[filename]).hexdigest()
                and file["primary"] == (filename == metadata["primary_file"])
                for filename, file in existing.items()
            )
        ):
            return version
    raise ValueError("BBSMC 已存在同版本，但文件、更新日志或列出状态不同；停止同步，不覆盖")


def already_synced(versions: list, metadata: dict, files: dict[str, bytes]) -> bool:
    version = matching_version(versions, metadata, files)
    return version is not None and len(version["files"]) == len(files)


def upload_files(metadata: dict, files: dict[str, bytes], token: str,
                 *, version_id: str | None = None) -> dict | None:
    boundary = f"dimensionworks-{uuid.uuid4().hex}"
    parts = [
        (f'--{boundary}\r\nContent-Disposition: form-data; name="data"\r\n'
         'Content-Type: application/json\r\n\r\n').encode()
        + json.dumps({} if version_id is not None else metadata, ensure_ascii=False).encode("utf-8")
    ]
    for filename, data in files.items():
        parts.extend([
            (f'\r\n--{boundary}\r\nContent-Disposition: form-data; name="{filename}"; '
             f'filename="{filename}"\r\nContent-Type: application/octet-stream\r\n\r\n').encode(),
            data,
        ])
    parts.append(f"\r\n--{boundary}--\r\n".encode())
    endpoint = "version" if version_id is None else f"version/{version_id}/file"
    size_mib = sum(len(data) for data in files.values()) / (1024 * 1024)
    print(f"BBSMC upload: {', '.join(files)} ({size_mib:.1f} MiB) -> {endpoint}", flush=True)
    # 创建/补附件均只提交一次；重跑前先核对已有文件，避免重复上传。
    return bbsmc_json(
        endpoint,
        token, data=b"".join(parts),
        content_type=f"multipart/form-data; boundary={boundary}",
    )


def sync_release(repository: str, tag: str, project_id: str, token: str,
                 *, dry_run: bool = False) -> str:
    if not re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+", tag):
        raise ValueError("只同步 vX.Y.Z 格式的正式发行版")
    release = github_json(repository, f"releases/tags/{tag}")
    if release["tag_name"] != tag:
        raise ValueError("GitHub 返回的发行标签与本次发布不一致")
    if not is_latest_release(repository, release):
        return f"BBSMC SKIP: {tag} 不是 GitHub 最新正式版"
    if not token and not dry_run:
        raise ValueError("未配置 GitHub Actions Secret BBSMC_TOKEN")
    version = tag[1:]
    files = {}
    assets_to_sync = (
        (f"DimensionWorks-{version}.mrpack", f"DimensionWorks-{version}.mrpack", ""),
        (f"DimensionWorks-{version}-update-manifest.tsv",
         f"DimensionWorks-{version}-update-manifest.zip", "manifest"),
        (f"DimensionWorks-Server-{version}-update-manifest.tsv",
         f"DimensionWorks-Server-{version}-update-manifest.zip", "manifest"),
        (f"DimensionWorks-Server-{version}-delta.zip",
         f"DimensionWorks-Server-{version}-delta.zip", ""),
        ("update-dimensionworks-server-windows-amd64.exe",
         "update-dimensionworks-server-windows-amd64.zip", "updater"),
        ("update-dimensionworks-server-linux-amd64.update",
         "update-dimensionworks-server-linux-amd64.zip", "updater"),
        ("update-dimensionworks-server-macos-arm64.update",
         "update-dimensionworks-server-macos-arm64.zip", "updater"),
    )
    for asset_name, upload_name, wrapper in assets_to_sync:
        assets = [asset for asset in release["assets"] if asset["name"] == asset_name]
        if len(assets) != 1 or assets[0]["state"] != "uploaded":
            raise ValueError(f"GitHub 发行版缺少唯一且已上传的 {asset_name}")
        print(f"BBSMC download: {asset_name} -> {upload_name}", flush=True)
        data = download_asset(repository, tag, assets[0])
        if wrapper:
            data = zip_attachment(asset_name, data, executable=wrapper == "updater")
        files[upload_name] = data
    metadata = version_metadata(release, project_id, files)
    versions = bbsmc_json(f"project/{project_id}/version", token)
    existing = matching_version(versions, metadata, files)
    if existing is not None and len(existing["files"]) == len(files):
        return f"BBSMC OK: {tag} 文件与更新日志已同步，无需重复上传"
    if dry_run:
        return f"BBSMC DRY-RUN OK: {tag} 已核对 MRPack、两个清单、服务端增量 ZIP、三个平台更新器与发行日志，未上传"
    # 下载期间可能已有更晚版本完成发布；写入前再次确认最新正式版身份。
    if not is_latest_release(repository, release):
        return f"BBSMC SKIP: {tag} 已被更新的 GitHub 正式版替代"
    if existing is None:
        primary = metadata["primary_file"]
        initial_metadata = dict(metadata, file_parts=[primary])
        uploaded = upload_files(initial_metadata, {primary: files[primary]}, token)
        existing = matching_version([uploaded], metadata, files)
        if existing is None:
            raise ValueError("BBSMC 返回的版本或客户端文件与本次上传不一致")
    names = {file["filename"] for file in existing["files"]}
    missing = {filename: data for filename, data in files.items() if filename not in names}
    # 建版请求只含客户端；其余附件逐个追加，避免合并为大请求。
    for filename in sorted(missing, key=lambda name: len(missing[name])):
        if not is_latest_release(repository, release):
            return f"BBSMC SKIP: {tag} 已被更新的 GitHub 正式版替代"
        upload_files(metadata, {filename: missing[filename]}, token, version_id=existing["id"])
    uploaded = bbsmc_json(f"version/{existing['id']}", token)
    if not already_synced([uploaded], metadata, files):
        raise ValueError("BBSMC 返回的版本、文件或更新日志与本次上传不一致")
    return f"BBSMC OK: {tag} MRPack、两个清单、服务端增量 ZIP、三个平台更新器及发行日志已同步（{uploaded['id']}）"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tag", required=True, help="正式发布工作流成功创建的 GitHub 标签")
    parser.add_argument("--dry-run", action="store_true", help="只读取并校验，不上传版本")
    args = parser.parse_args()
    try:
        print(sync_release(
            os.environ["GITHUB_REPOSITORY"], args.tag,
            os.environ["BBSMC_PROJECT_ID"], os.environ.get("BBSMC_TOKEN", ""),
            dry_run=args.dry_run,
        ))
    except (KeyError, ValueError, RuntimeError, OSError, zipfile.BadZipFile,
            subprocess.CalledProcessError) as error:
        if isinstance(error, subprocess.CalledProcessError):
            message = error.stderr.strip()
        else:
            message = str(error)
        print(f"BBSMC FAIL: {message}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
