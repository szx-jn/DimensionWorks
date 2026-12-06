#!/usr/bin/env python3
"""Build a Modrinth-format (.mrpack) package from manifest/mods.json."""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import shutil
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path
from typing import Any

sys.path.insert(0, str(Path(__file__).resolve().parent))
import fixed_source  # noqa: E402
import pack_hook  # noqa: E402  (sibling packaging preflight hook)
import pack_manifest  # noqa: E402  (sibling update manifest helpers)
import pack_version  # noqa: E402  (sibling release version rules)


ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "manifest" / "mods.json"
SHADER_MANIFEST = ROOT / "manifest" / "shaderpacks.json"
DEFAULT_INSTANCE_DIR = (
    Path.home() / "Library" / "Application Support" / "minecraft" / "versions" / "DimensionWorks"
)
NEOFORGE_VERSION = next(
    line.split("=", 1)[1].strip()
    for line in (ROOT / "gradle.properties").read_text().splitlines()
    if line.startswith("neoforge_version=")
)
USER_AGENT = "DimensionWorks-Packager/0.1"
CF_API_KEY = os.environ.get("CF_API_KEY", "").strip()
GITHUB_TOKEN = (
    os.environ.get("GH_TOKEN", "").strip()
    or os.environ.get("GITHUB_TOKEN", "").strip()
)
OVERRIDE_DIRS = ("defaultconfigs", "kubejs", "resourcepacks")
VERBOSE = False
REPO_CONFIG_OVERRIDE_DIRS = ("config",)
REPO_UI_OVERRIDES = (
    Path("config/fancymenu"),
    Path("config/drippyloadingscreen"),
    Path("config/ModernUI/client.toml"),
    Path("config/cumulus_menus-client.toml"),
    Path("config/jade/jade.json"),
    Path("config/minemenu-common.toml"),
)
IGNORED_OVERRIDE_FILES = {".DS_Store", "README", "README.md"}
INSTANCE_CONFIG_TREES = (
    (Path("config"), Path("config"), True),
    (Path("defaultconfigs"), Path("defaultconfigs"), False),
    (Path("local"), Path("local"), False),
    (Path("kubejs/config"), Path("kubejs/config"), False),
)
INSTANCE_CONFIG_FILES = (
    Path("options.txt"),
    Path("log4j2.xml"),
    Path("rhino.local.properties"),
    Path("CustomSkinLoader/CustomSkinLoader.json"),
    Path("minemenu/menu.json"),
)
REPO_OVERRIDE_FILES = (Path("options.txt"),)


def request_json(url: str) -> Any:
    headers = {"User-Agent": USER_AGENT}
    if (urllib.parse.urlparse(url).hostname or "") == "api.github.com" and GITHUB_TOKEN:
        headers["Authorization"] = f"Bearer {GITHUB_TOKEN}"
    request = urllib.request.Request(url, headers=headers)
    last_error: Exception | None = None
    for attempt in range(4):
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                return json.load(response)
        except urllib.error.HTTPError as error:
            if not 500 <= error.code < 600 or attempt == 3:
                raise
            last_error = error
        except (OSError, TimeoutError, urllib.error.URLError) as error:
            if attempt == 3:
                raise
            last_error = error
        time.sleep(2**attempt)
    if last_error is not None:
        raise last_error
    raise RuntimeError(f"Unable to fetch JSON from {url}")


def github_release_download_parts(url: str) -> tuple[str, str, str, str] | None:
    parsed = urllib.parse.urlparse(url)
    if parsed.hostname != "github.com":
        return None
    parts = [urllib.parse.unquote(part) for part in parsed.path.strip("/").split("/")]
    if len(parts) != 6 or parts[2:4] != ["releases", "download"]:
        return None
    return parts[0], parts[1], parts[4], parts[5]


def download_github_release_api(url: str, destination: Path) -> bool:
    parts = github_release_download_parts(url)
    if parts is None:
        return False
    owner, repository, tag, filename = parts
    release_url = (
        f"https://api.github.com/repos/{owner}/{repository}/releases/tags/"
        f"{urllib.parse.quote(tag, safe='')}"
    )
    release = request_json(release_url)
    asset = next(
        (entry for entry in release.get("assets", []) if entry.get("name") == filename),
        None,
    )
    if asset is None or not asset.get("url"):
        raise RuntimeError(f"GitHub release asset not found: {owner}/{repository} {tag} {filename}")

    headers = {
        "User-Agent": USER_AGENT,
        "Accept": "application/octet-stream",
    }
    if GITHUB_TOKEN:
        headers["Authorization"] = f"Bearer {GITHUB_TOKEN}"
    request = urllib.request.Request(asset["url"], headers=headers)
    with urllib.request.urlopen(request, timeout=180) as response:
        with destination.open("wb") as output:
            shutil.copyfileobj(response, output)
    return True


def download(url: str, destination: Path) -> None:
    headers = {"User-Agent": USER_AGENT}
    host = urllib.parse.urlparse(url).hostname or ""
    if host.endswith("forgecdn.net") and CF_API_KEY:
        headers["x-api-key"] = CF_API_KEY

    last_error: Exception | None = None
    for attempt in range(4):
        request = urllib.request.Request(url, headers=headers)
        try:
            with urllib.request.urlopen(request, timeout=180) as response:
                with destination.open("wb") as output:
                    shutil.copyfileobj(response, output)
            return
        except (OSError, TimeoutError, urllib.error.URLError) as error:
            last_error = error
            if attempt == 3:
                break
            time.sleep(2**attempt)
    if last_error is not None:
        if (
            isinstance(last_error, urllib.error.HTTPError)
            and 500 <= last_error.code < 600
            and download_github_release_api(url, destination)
        ):
            return
        raise last_error


def hashes(path: Path) -> tuple[str, str, int]:
    sha1 = hashlib.sha1()
    sha512 = hashlib.sha512()
    size = 0
    with path.open("rb") as source:
        while chunk := source.read(1024 * 1024):
            size += len(chunk)
            sha1.update(chunk)
            sha512.update(chunk)
    return sha1.hexdigest(), sha512.hexdigest(), size


def cached_file(cache_dir: Path, source: str, filename: str, url: str) -> Path:
    destination = cache_dir / source / filename
    destination.parent.mkdir(parents=True, exist_ok=True)
    if not destination.is_file() or destination.stat().st_size == 0:
        if VERBOSE:
            print(f"download: {url}")
        download(url, destination)
    return destination


def environment(mod: dict[str, Any]) -> dict[str, str]:
    requirement = "required" if mod.get("required", True) else "optional"
    supported = mod["environment"]
    if supported == "both":
        return {"client": requirement, "server": requirement}
    if supported == "client":
        return {"client": requirement, "server": "unsupported"}
    if supported == "server":
        return {"client": "unsupported", "server": requirement}
    raise ValueError(f"{mod['id']}: unsupported environment {supported!r}")


def mod_file(
    mod: dict[str, Any],
    filename: str,
    download_url: str,
    sha1: str,
    sha512: str,
    size: int,
) -> dict[str, Any]:
    return {
        "path": f"mods/{filename}",
        "hashes": {"sha1": sha1, "sha512": sha512},
        "env": environment(mod),
        "downloads": [download_url],
        "fileSize": size,
    }


def shaderpack_file(
    filename: str,
    download_url: str,
    sha1: str,
    sha512: str,
    size: int,
) -> dict[str, Any]:
    return {
        "path": f"shaderpacks/{filename}",
        "hashes": {"sha1": sha1, "sha512": sha512},
        "downloads": [download_url],
        "fileSize": size,
    }


def verify_shader_hashes(
    shaderpack: dict[str, Any],
    sha1: str,
    sha512: str,
    size: int,
) -> None:
    identity = shaderpack["id"]
    if sha1.lower() != shaderpack["sha1"].lower():
        raise ValueError(f"{identity}: SHA-1 mismatch: expected {shaderpack['sha1']}, got {sha1}")
    if sha512.lower() != shaderpack["sha512"].lower():
        raise ValueError(
            f"{identity}: SHA-512 mismatch: expected {shaderpack['sha512']}, got {sha512}"
        )
    if size != int(shaderpack["size"]):
        raise ValueError(f"{identity}: size mismatch: expected {shaderpack['size']}, got {size}")


def resolve_shaderpack_modrinth(shaderpack: dict[str, Any]) -> dict[str, Any]:
    version = request_json(
        f"https://api.modrinth.com/v2/version/{shaderpack['version_id']}"
    )
    selected = next(
        (
            item
            for item in version.get("files", [])
            if item.get("filename") == shaderpack["filename"]
        ),
        None,
    )
    if selected is None:
        raise ValueError(
            f"{shaderpack['id']}: Modrinth version has no file {shaderpack['filename']!r}"
        )
    sha1 = selected["hashes"]["sha1"]
    sha512 = selected["hashes"]["sha512"]
    size = int(selected["size"])
    verify_shader_hashes(shaderpack, sha1, sha512, size)
    return shaderpack_file(shaderpack["filename"], selected["url"], sha1, sha512, size)


def resolve_shaderpack_curseforge(
    shaderpack: dict[str, Any], cache_dir: Path
) -> dict[str, Any]:
    url = curseforge_url(shaderpack)
    path = cached_file(cache_dir, "shaderpacks", shaderpack["file_name"], url)
    sha1, sha512, size = hashes(path)
    verify_shader_hashes(shaderpack, sha1, sha512, size)
    return shaderpack_file(shaderpack["file_name"], url, sha1, sha512, size)


def resolve_modrinth(mod: dict[str, Any]) -> dict[str, Any]:
    version = request_json(f"https://api.modrinth.com/v2/version/{mod['version_id']}")
    files = version.get("files", [])
    selected = next((item for item in files if item.get("primary")), None)
    if selected is None and files:
        selected = files[0]
    if selected is None:
        raise ValueError(f"{mod['id']}: Modrinth version has no files")
    return mod_file(
        mod,
        selected["filename"],
        selected["url"],
        selected["hashes"]["sha1"],
        selected["hashes"]["sha512"],
        selected["size"],
    )


def curseforge_url(mod: dict[str, Any]) -> str:
    file_id = int(mod["file_id"])
    return (
        f"https://edge.forgecdn.net/files/{file_id // 1000}/{file_id % 1000:03d}/"
        f"{urllib.parse.quote(mod['file_name'])}"
    )


def resolve_curseforge(mod: dict[str, Any], cache_dir: Path) -> dict[str, Any]:
    url = curseforge_url(mod)
    path = cached_file(cache_dir, "curseforge", mod["file_name"], url)
    sha1, sha512, size = hashes(path)
    return mod_file(mod, mod["file_name"], url, sha1, sha512, size)


def resolve_github(mod: dict[str, Any], cache_dir: Path) -> dict[str, Any]:
    url = (
        f"https://github.com/{mod['repository']}/releases/download/"
        f"{urllib.parse.quote(mod['release'])}/{urllib.parse.quote(mod['asset'])}"
    )
    path = cached_file(cache_dir, "github", mod["asset"], url)
    sha1, sha512, size = hashes(path)
    return mod_file(mod, mod["asset"], url, sha1, sha512, size)


def in_repo_jar(mod: dict[str, Any]) -> Path:
    project = ROOT / mod["project_path"]
    jar = project / "build" / "libs" / f"{mod['id']}-{mod['version']}.jar"
    if not jar.is_file():
        raise FileNotFoundError(
            f"{mod['id']}: missing {jar}. Build it first with "
            f"`gradle build --no-daemon` in {project}."
        )
    return jar


def copy_override_tree(
    source_root: Path,
    overrides_root: Path,
    *,
    destination_root: Path | None = None,
    ignored_files: frozenset[str] = IGNORED_OVERRIDE_FILES,
    excluded_paths: tuple[Path, ...] = (),
    required: bool = False,
) -> int:
    copied = 0
    if not source_root.is_dir():
        if required:
            raise FileNotFoundError(f"missing required override directory: {source_root}")
        return copied
    tree_destination = destination_root or Path(source_root.name)
    for source in source_root.rglob("*"):
        if not source.is_file() or source.name in ignored_files:
            continue
        relative = tree_destination / source.relative_to(source_root)
        if any(relative.is_relative_to(excluded) for excluded in excluded_paths):
            continue
        destination = overrides_root / relative
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(source, destination)
        copied += 1
    return copied


def copy_override_file(
    source: Path,
    overrides_root: Path,
    destination_relative: Path,
) -> int:
    if not source.is_file():
        return 0
    destination = overrides_root / destination_relative
    destination.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, destination)
    return 1


def validate_platform(manifest: dict[str, Any]) -> None:
    minecraft = manifest.get("minecraft", {})
    if minecraft.get("version") != "1.21.1" or minecraft.get("loader") != "neoforge":
        raise ValueError("packaging requires a complete Minecraft 1.21.1 NeoForge manifest")


def build_pack(
    version: str,
    output: Path,
    cache_dir: Path,
    instance_dir: Path,
    manifest_output: Path | None = None,
    base_release: str | None = None,
) -> str:
    manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
    validate_platform(manifest)
    shader_manifest = json.loads(SHADER_MANIFEST.read_text(encoding="utf-8"))
    index_files: list[dict[str, Any]] = []
    in_repo_mods: list[Path] = []
    seen_paths: set[str] = set()

    for mod in manifest["mods"]:
        source = mod["source"]
        if source == "modrinth":
            entry = resolve_modrinth(mod)
        elif source == "curseforge":
            entry = resolve_curseforge(mod, cache_dir)
        elif source == "github-release":
            entry = resolve_github(mod, cache_dir)
        elif source in {"in-repo", "github-source"}:
            jar = in_repo_jar(mod) if source == "in-repo" else fixed_source.build_jar(mod, cache_dir)
            destination_name = jar.name
            entry = mod_file(
                mod,
                destination_name,
                f"built-source://{mod['id']}",
                "",
                "",
                0,
            )
            entry.pop("downloads", None)
            entry.pop("hashes", None)
            entry.pop("fileSize", None)
            in_repo_mods.append(jar)
        else:
            raise ValueError(f"{mod['id']}: unsupported source {source!r}")

        path = entry["path"]
        if path in seen_paths:
            raise ValueError(f"duplicate pack path: {path}")
        seen_paths.add(path)
        if source not in {"in-repo", "github-source"}:
            index_files.append(entry)

    shaderpacks = shader_manifest["shaderpacks"]
    for shaderpack in shaderpacks:
        source = shaderpack["source"]
        if source == "modrinth":
            entry = resolve_shaderpack_modrinth(shaderpack)
        elif source == "curseforge":
            entry = resolve_shaderpack_curseforge(shaderpack, cache_dir)
        else:
            raise ValueError(
                f"{shaderpack['id']}: unsupported shaderpack source {source!r}"
            )
        path = entry["path"]
        if path in seen_paths:
            raise ValueError(f"duplicate pack path: {path}")
        seen_paths.add(path)
        index_files.append(entry)

    staging = output.parent / f".{output.stem}.staging"
    if staging.exists():
        shutil.rmtree(staging)
    staging.mkdir(parents=True)

    index = {
        "formatVersion": 1,
        "game": "minecraft",
        "versionId": version,
        "name": "DimensionWorks",
        "summary": "多维度工业自动化整合包",
        "files": index_files,
        "dependencies": {
            "minecraft": manifest["minecraft"]["version"],
            "neoforge": NEOFORGE_VERSION,
        },
    }
    (staging / "modrinth.index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    overrides = staging / "overrides"
    copied = 0
    for directory in REPO_CONFIG_OVERRIDE_DIRS:
        copied += copy_override_tree(ROOT / directory, overrides)
    for directory in OVERRIDE_DIRS:
        copied += copy_override_tree(ROOT / directory, overrides)
    for source_relative, destination_relative, required in INSTANCE_CONFIG_TREES:
        copied += copy_override_tree(
            instance_dir / source_relative,
            overrides,
            destination_root=destination_relative,
            ignored_files=frozenset(),
            excluded_paths=REPO_UI_OVERRIDES,
            required=required,
        )
    for relative in INSTANCE_CONFIG_FILES:
        copied += copy_override_file(instance_dir / relative, overrides, relative)

    for relative in REPO_OVERRIDE_FILES:
        copied += copy_override_file(ROOT / relative, overrides, relative)
    (overrides / "VERSION").write_text(f"{version}\n", encoding="utf-8")
    copied += 1

    mods_override = overrides / "mods"
    mods_override.mkdir(parents=True, exist_ok=True)
    for jar in in_repo_mods:
        shutil.copy2(jar, mods_override / jar.name)
    copied += len(in_repo_mods)

    release = f"v{version}"
    update_manifest = pack_manifest.make_client_manifest(
        index_files,
        staging,
        version,
        release,
        base_release,
    )
    manifest_bytes = pack_manifest.render_manifest(update_manifest)
    if manifest_output is not None:
        manifest_output.parent.mkdir(parents=True, exist_ok=True)
        manifest_output.write_bytes(manifest_bytes)

    output.parent.mkdir(parents=True, exist_ok=True)
    archive_paths = [
        "modrinth.index.json",
        *(
            path.relative_to(staging).as_posix()
            for path in sorted(overrides.rglob("*"))
            if path.is_file()
        ),
    ]
    pack_manifest.validate_no_updater_scripts(archive_paths)
    with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        archive.write(staging / "modrinth.index.json", "modrinth.index.json")
        for path in sorted(overrides.rglob("*")):
            if path.is_file():
                archive.write(path, path.relative_to(staging).as_posix())
    shutil.rmtree(staging)

    return (
        f"{output} ({output.stat().st_size} bytes), "
        f"{len(index_files)} downloaded files, {len(in_repo_mods)} in-repo mods, "
        f"{len(shaderpacks)} shaderpacks, "
        f"{copied - len(in_repo_mods)} override files"
    )


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--version", default=None)
    parser.add_argument(
        "--dimension-complete",
        action="store_true",
        help="bump the minor version because a dimension was completed",
    )
    parser.add_argument(
        "--major-bump",
        action="store_true",
        help="bump the major version only when explicitly requested",
    )
    parser.add_argument("--skip-hook", action="store_true", help="skip the packaging preflight hook")
    parser.add_argument("--skip-build", action="store_true", help="skip in-repo mod builds in the hook")
    parser.add_argument("--verbose", action="store_true", help="print every hook step and download")
    parser.add_argument(
        "--output",
        type=Path,
        default=None,
    )
    parser.add_argument(
        "--manifest-output",
        type=Path,
        default=None,
        help="write the standalone client update manifest here",
    )
    parser.add_argument(
        "--base-release",
        default=None,
        help="previous release tag used by update compatibility",
    )
    parser.add_argument(
        "--cache-dir",
        type=Path,
        default=Path("/private/tmp/dimensionworks-pack-cache"),
    )
    parser.add_argument(
        "--instance-dir",
        type=Path,
        default=DEFAULT_INSTANCE_DIR,
        help="game instance root containing config/ (default: %(default)s)",
    )
    args = parser.parse_args()
    global VERBOSE
    VERBOSE = args.verbose
    try:
        version = pack_version.resolve_version(
            args.version,
            dimension_complete=args.dimension_complete,
            major_bump=args.major_bump,
        )
    except pack_version.VersionRuleError as error:
        print("PACK-HOOK FAIL")
        print("step: pack-version")
        print(f"detail: {error}")
        raise SystemExit(1)
    output = args.output or Path("/Users/szx/Desktop/整合包产物") / f"DimensionWorks-{version}.mrpack"
    manifest_output = args.manifest_output or output.with_name(
        f"{output.stem}-update-manifest.tsv"
    )
    hook_summary = "skipped"
    if not args.skip_hook:
        ok, message = pack_hook.run_all(
            args.instance_dir.expanduser().resolve(),
            skip_build=args.skip_build,
            verbose=args.verbose,
            requested_version=str(version),
            dimension_complete=args.dimension_complete,
            major_bump=args.major_bump,
        )
        if not ok:
            print("PACK-HOOK FAIL")
            print(message)
            raise SystemExit(1)
        hook_summary = message
    pack_summary = build_pack(
        str(version),
        output.resolve(),
        args.cache_dir.resolve(),
        args.instance_dir.expanduser().resolve(),
        manifest_output=manifest_output.resolve(),
        base_release=args.base_release,
    )
    pack_version.write_current_version(version)
    print(f"PACK OK: {pack_summary} | hook: {hook_summary}")


if __name__ == "__main__":
    main()
