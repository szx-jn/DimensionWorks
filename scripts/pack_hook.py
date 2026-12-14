#!/usr/bin/env python3
"""Packaging preflight hook for DimensionWorks.

Runs every check that must pass before `scripts/package_mrpack.py` builds a
`.mrpack`, and reports only two things:

* on failure: the failing step name plus the captured error log
* on success: a single summary line

`package_mrpack.py` calls this automatically, so a normal packaging run cannot
skip the hook unless it is asked to with `--skip-hook`.

Usage:
    python3 scripts/pack_hook.py            # terse: errors or one success line
    python3 scripts/pack_hook.py --verbose  # also print each step result
    python3 scripts/pack_hook.py --skip-build
"""

from __future__ import annotations

import argparse
import json
import math
import os
import re
import shutil
import subprocess
import sys
import time
from dataclasses import dataclass, field
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import fixed_source  # noqa: E402
import check_localization  # noqa: E402  (sibling localization coverage check)
import check_jei_details  # noqa: E402  (client tooltip metadata and fuel data)
import pack_manifest  # noqa: E402  (sibling update manifest helpers)
import pack_version  # noqa: E402  (sibling release version rules)

ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "manifest" / "mods.json"
SHADER_MANIFEST = ROOT / "manifest" / "shaderpacks.json"
DEFAULT_INSTANCE_DIR = (
    Path.home() / "Library" / "Application Support" / "minecraft" / "versions" / "DimensionWorks"
)
ERROR_LOG_LINES = 40
BUILD_TIMEOUT_SECONDS = 900

KUBEJS_JSON_ROOTS = ("kubejs/data", "kubejs/assets")
SELF_PROPAGATION_CHECK = ROOT / "scripts" / "check_cave_self_propagation.js"
QUEST_CHAPTER_DIR = ROOT / "config" / "ftbquests" / "quests" / "chapters"
RECIPE_SOURCE_DIRS = ("kubejs/server_scripts", "kubejs/startup_scripts", "kubejs/client_scripts")
LOCALIZATION_OVERRIDE_ROOT = ROOT / "mods" / "dimensionworks-localization"


@dataclass
class CheckResult:
    name: str
    ok: bool
    detail: str = ""
    log: list[str] = field(default_factory=list)


def run(command: list[str], cwd: Path) -> tuple[int, list[str]]:
    process = subprocess.run(
        command,
        cwd=str(cwd),
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        timeout=BUILD_TIMEOUT_SECONDS,
    )
    return process.returncode, process.stdout.splitlines()


def tail(lines: list[str]) -> list[str]:
    if len(lines) <= ERROR_LOG_LINES:
        return lines
    return [f"... {len(lines) - ERROR_LOG_LINES} earlier lines omitted ...", *lines[-ERROR_LOG_LINES:]]


def check_manifest() -> CheckResult:
    manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
    problems: list[str] = []
    required_fields = {
        "modrinth": ("project_id", "version_id"),
        "curseforge": ("file_id", "file_name"),
        "github-release": ("repository", "release", "asset"),
        "github-source": ("repository", "commit", "source_sha256", "file_name", "sha256", "version"),
        "in-repo": ("project_path", "version"),
    }
    for mod in manifest.get("mods", []):
        source = mod.get("source")
        if source not in required_fields:
            problems.append(f"{mod.get('id')}: unsupported source {source!r}")
            continue
        if source == "github-source":
            try:
                fixed_source.validate_source(mod)
            except ValueError as error:
                problems.append(f"{mod.get('id')}: {error}")
        for field_name in required_fields[source]:
            value = mod.get(field_name)
            if not value:
                problems.append(f"{mod.get('id')}: missing {field_name}")
            elif isinstance(value, str) and "pending" in value.lower():
                problems.append(f"{mod.get('id')}: {field_name}={value} is not a fixed version")
    return CheckResult("manifest", not problems, f"{len(manifest.get('mods', []))} mods", problems)


def check_jei_tooltips() -> CheckResult:
    problems = check_jei_details.check()
    return CheckResult("jei-jade-details", not problems, "client metadata and fuel profiles", problems)


def check_localization_overlay(instance_dir: Path) -> CheckResult:
    report = check_localization.build_report(instance_dir, LOCALIZATION_OVERRIDE_ROOT)
    detail = (
        f"{report.namespace_count} namespaces, "
        f"{report.language_key_count} language keys, "
        f"{report.manual_page_count} manual pages"
    )
    log = [] if report.ok else check_localization.format_failure(report).splitlines()
    return CheckResult("localization", report.ok, detail, log)


def check_instance(instance_dir: Path) -> CheckResult:
    missing = [str(path) for path in (instance_dir / "config",) if not path.is_dir()]
    return CheckResult("instance-config", not missing, str(instance_dir), missing)


def check_update_assets() -> CheckResult:
    problems: list[str] = []
    windows_dir = ROOT / "update-Windows"
    for name in ("go.mod", "main.go", "main_test.go", "console_windows.go", "console_other.go"):
        if not (windows_dir / name).is_file():
            problems.append(f"missing Go Windows updater source: update-Windows/{name}")
    for legacy in (
        "update-dimensionworks-client.bat",
        "update-dimensionworks-server.bat",
    ):
        if (ROOT / "release-updaters" / legacy).exists():
            problems.append(f"obsolete Windows batch updater must be removed: release-updaters/{legacy}")

    release_workflow = ROOT / ".github" / "workflows" / "release-pack.yml"
    version_gate = (
        ROOT
        / "mods"
        / "dimensionworks-version-gate"
        / "src"
        / "main"
        / "java"
        / "dev"
        / "szx"
        / "dimensionworks"
        / "versiongate"
        / "client"
        / "VersionMismatchScreen.java"
    )
    expected_assets = (
        "update-dimensionworks-client-windows-amd64.exe",
        "update-dimensionworks-server-windows-amd64.exe",
        "update-dimensionworks-server-linux-amd64",
        "update-dimensionworks-client-macos-arm64",
        "update-dimensionworks-server-macos-arm64",
    )
    try:
        workflow_text = release_workflow.read_text(encoding="utf-8")
        for asset in expected_assets:
            if asset not in workflow_text:
                problems.append(f"release workflow is missing updater asset: {asset}")
        gate_text = version_gate.read_text(encoding="utf-8")
        if "LocalUpdaterLauncher.launch(" not in gate_text:
            problems.append("version gate does not delegate to the local updater launcher")
        launcher_text = (version_gate.parent / "LocalUpdaterLauncher.java").read_text(encoding="utf-8")
        for asset in expected_assets:
            if "-client-" in asset and asset not in launcher_text:
                problems.append(f"local updater launcher does not select updater asset: {asset}")
    except OSError as error:
        problems.append(f"cannot validate updater release integration: {error}")

    try:
        pack_manifest.render_manifest(
            pack_manifest.UpdateManifest(
                kind="client",
                version="0.0.1",
                release="v0.0.1",
                base="none",
                entries=(),
            )
        )
    except pack_manifest.ManifestError as error:
        problems.append(f"manifest validator failed: {error}")

    return CheckResult(
        "update-assets",
        not problems,
        "native Go sources and consistent Windows amd64, Linux amd64, macOS arm64 release assets",
        problems,
    )


def check_shaderpack_manifest() -> CheckResult:
    try:
        manifest = json.loads(SHADER_MANIFEST.read_text(encoding="utf-8"))
    except (OSError, UnicodeDecodeError, json.JSONDecodeError) as error:
        return CheckResult("shaderpack-manifest", False, "invalid manifest", [str(error)])

    problems: list[str] = []
    if manifest.get("schema_version") != 1:
        problems.append(f"unsupported schema_version {manifest.get('schema_version')!r}")
    shaderpacks = manifest.get("shaderpacks")
    if not isinstance(shaderpacks, list) or not shaderpacks:
        return CheckResult(
            "shaderpack-manifest", False, "no shaderpacks", problems + ["shaderpacks must be a non-empty list"]
        )

    required_fields = {
        "modrinth": ("project_id", "version_id", "filename"),
        "curseforge": ("project_id", "file_id", "file_name"),
    }
    filenames: set[str] = set()
    for shaderpack in shaderpacks:
        identity = shaderpack.get("id", "<missing id>")
        source = shaderpack.get("source")
        if source not in required_fields:
            problems.append(f"{identity}: unsupported source {source!r}")
            continue
        for field_name in (
            *required_fields[source],
            "name",
            "homepage",
            "sha1",
            "sha512",
            "size",
        ):
            value = shaderpack.get(field_name)
            if value is None or value == "":
                problems.append(f"{identity}: missing {field_name}")
            elif isinstance(value, str) and "pending" in value.lower():
                problems.append(f"{identity}: {field_name}={value} is not a fixed version")

        filename = shaderpack.get("filename") or shaderpack.get("file_name")
        if filename:
            if filename in filenames:
                problems.append(f"{identity}: duplicate shaderpack filename {filename!r}")
            filenames.add(filename)

        sha1 = shaderpack.get("sha1", "")
        sha512 = shaderpack.get("sha512", "")
        if not isinstance(sha1, str) or not re.fullmatch(r"[0-9a-fA-F]{40}", sha1):
            problems.append(f"{identity}: sha1 must be a 40-character hex digest")
        if not isinstance(sha512, str) or not re.fullmatch(r"[0-9a-fA-F]{128}", sha512):
            problems.append(f"{identity}: sha512 must be a 128-character hex digest")
        size = shaderpack.get("size")
        if not isinstance(size, int) or size <= 0:
            problems.append(f"{identity}: size must be a positive integer")
        if source == "curseforge" and not isinstance(shaderpack.get("file_id"), int):
            problems.append(f"{identity}: file_id must be an integer")

    return CheckResult(
        "shaderpack-manifest", not problems, f"{len(shaderpacks)} shaderpacks", problems
    )


def check_pack_version(
    requested_version: str | None,
    *,
    dimension_complete: bool,
    major_bump: bool,
    version_file: Path = pack_version.VERSION_FILE,
) -> CheckResult:
    try:
        current = pack_version.read_current_version(version_file)
        target = pack_version.resolve_version(
            requested_version,
            dimension_complete=dimension_complete,
            major_bump=major_bump,
            current=current,
        )
    except pack_version.VersionRuleError as error:
        return CheckResult("pack-version", False, "invalid release version", [str(error)])
    return CheckResult("pack-version", True, f"{current} -> {target}")


def check_json() -> CheckResult:
    problems: list[str] = []
    files = [MANIFEST, SHADER_MANIFEST]
    for relative in KUBEJS_JSON_ROOTS:
        files.extend(sorted((ROOT / relative).rglob("*.json")))
    quest_root = ROOT / "config" / "ftbquests"
    if quest_root.is_dir():
        files.extend(sorted(quest_root.rglob("*.json")))
    for path in files:
        try:
            json.loads(path.read_text(encoding="utf-8"))
        except (OSError, UnicodeDecodeError, json.JSONDecodeError) as error:
            problems.append(f"{path.relative_to(ROOT)}: {error}")
    return CheckResult("json", not problems, f"{len(files)} files", problems)


def check_kubejs_syntax() -> CheckResult:
    node = shutil.which("node")
    files = sorted(
        path for directory in RECIPE_SOURCE_DIRS for path in (ROOT / directory).rglob("*.js")
    )
    if not files:
        return CheckResult("kubejs-syntax", True, "no scripts")
    if node is None:
        return CheckResult("kubejs-syntax", False, "node is required to validate KubeJS syntax")
    problems: list[str] = []
    for path in files:
        code, output = run([node, "--check", str(path)], ROOT)
        if code != 0:
            problems.append(f"{path.relative_to(ROOT)}: {' / '.join(output[-3:])}")
    return CheckResult("kubejs-syntax", not problems, f"{len(files)} scripts", problems)


def check_self_propagation() -> CheckResult:
    """Re-run the cave self-propagation recipe rules against a stub Create API."""
    node = shutil.which("node")
    if node is None:
        return CheckResult("self-propagation", False, "node is required to run the self-propagation check")
    if not SELF_PROPAGATION_CHECK.is_file():
        return CheckResult("self-propagation", False, f"checker missing: {SELF_PROPAGATION_CHECK.relative_to(ROOT)}")
    code, output = run([node, str(SELF_PROPAGATION_CHECK)], ROOT)
    detail = output[-1] if output else f"exit {code}"
    return CheckResult("self-propagation", code == 0, detail, output if code else [])


def has_dependency_cycle(graph: dict[str, set[str]]) -> bool:
    """Return whether a directed dependency graph contains a cycle."""
    colour: dict[str, int] = {}
    for start in graph:
        if colour.get(start, 0) == 2:
            continue
        stack: list[tuple[str, bool]] = [(start, False)]
        while stack:
            current, exiting = stack.pop()
            if exiting:
                colour[current] = 2
                continue

            state = colour.get(current, 0)
            if state == 1:
                return True
            if state == 2:
                continue

            colour[current] = 1
            stack.append((current, True))
            for dependency in sorted(graph.get(current, ()), reverse=True):
                if dependency not in graph:
                    continue
                dependency_state = colour.get(dependency, 0)
                if dependency_state == 1:
                    return True
                if dependency_state == 0:
                    stack.append((dependency, False))
    return False


def quest_document(path: Path) -> dict:
    # 仓库内的章节、分组和语言文件只使用 SNBT 与 JSON 的公共子集。
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        raise ValueError(f"{path.name}: {error}") from error
    if not isinstance(data, dict):
        raise ValueError(f"{path.name}: 根节点必须是对象")
    return data


def quest_entries(parent: dict, field_name: str, *, required: bool = False) -> list[dict]:
    entries = parent.get(field_name, [])
    if not isinstance(entries, list) or not all(isinstance(entry, dict) for entry in entries):
        raise ValueError(f"{field_name} 必须是对象列表")
    if required and not entries:
        raise ValueError(f"{parent.get('id', '')} 缺少 {field_name}")
    return entries


def check_quest_graph() -> CheckResult:
    directory = QUEST_CHAPTER_DIR.parent
    chapters = sorted(QUEST_CHAPTER_DIR.glob("*.snbt"))
    if not chapters:
        return CheckResult("quest-graph", False, "缺少任务章节", [str(QUEST_CHAPTER_DIR)])
    problems: list[str] = []
    kinds: dict[str, str] = {}
    quests: dict[str, set[str]] = {}
    links: dict[str, str] = {}
    criteria: dict[str, dict] = {}

    def register(entry: dict, kind: str) -> str:
        # FTB 以有符号 long 解析，越界会随机换号，导致已有存档和前置引用失效。
        key = entry.get("id")
        if not isinstance(key, str) or not re.fullmatch(r"[0-7][0-9A-F]{15}", key) or int(key, 16) == 0:
            raise ValueError(f"{kind} ID 无效 {key!r}")
        if key in kinds:
            problems.append(f"{kind} 与 {kinds[key]} 重复使用 ID {key}")
        kinds[key] = kind
        return key

    def check_record(task: dict) -> None:
        name = task.get("advancement", "")
        if not isinstance(name, str) or not re.fullmatch(r"[a-z0-9_]+:[a-z0-9_/]+", name):
            raise ValueError(f"{task['id']} 进度名无效 {name!r}")
        if name not in criteria:
            namespace, key = name.split(":")
            base = ROOT / "kubejs/data" if namespace == "dimensionworks" else (
                ROOT / "mods" / namespace.replace("_", "-") / "src/main/resources/data"
            )
            criteria[name] = quest_document(base / namespace / "advancement" / f"{key}.json")["criteria"]
        # 不写条件时，FTB 检查整项进度，例如最终的七阶段复核。
        if task.get("criterion") and task["criterion"] not in criteria[name]:
            problems.append(f"{task['id']} 引用了不存在的条件 {name} / {task['criterion']}")

    try:
        path = directory / "chapter_groups.snbt"
        for group in quest_entries(quest_document(path), "chapter_groups", required=True):
            register(group, "chapter_group")
        for path in chapters:
            chapter = quest_document(path)
            if register(chapter, "chapter") != path.stem or chapter.get("filename") != path.stem:
                problems.append(f"{path.name} 章节 ID、文件名不一致")
            if kinds.get(chapter.get("group")) != "chapter_group":
                problems.append(f"{path.name} 引用的分组不存在")
            for image in quest_entries(chapter, "images"):
                register(image, "chapter_image")
            nodes = quest_entries(chapter, "quests", required=True)
            shortcuts = quest_entries(chapter, "quest_links")
            occupied = set()
            for node in nodes + shortcuts:
                point = (node.get("x"), node.get("y"))
                if not all(type(n) in (int, float) and math.isfinite(n) for n in point):
                    problems.append(f"{path.name} 坐标无效 {point}")
                elif point in occupied:
                    problems.append(f"{path.name} 节点重叠 {point}")
                else:
                    occupied.add(point)
            for shortcut in shortcuts:
                links[register(shortcut, "quest_link")] = shortcut["linked_quest"]
            for quest in nodes:
                key = register(quest, "quest")
                deps = quest.get("dependencies", [])
                if not isinstance(deps, list) or not all(isinstance(dep, str) for dep in deps):
                    raise ValueError(f"{key} 前置必须是 ID 列表")
                quests[key] = set(deps)
                for task in quest_entries(quest, "tasks", required=True):
                    register(task, "task")
                    if task["type"] == "advancement":
                        check_record(task)
                for reward in quest_entries(quest, "rewards"):
                    register(reward, "reward")

        required = {f"{kind}.{key}.title" for key, kind in kinds.items() if kind in ("chapter_group", "chapter")}
        languages = {lang: quest_document(directory / "lang" / f"{lang}.snbt") for lang in ("zh_cn", "en_us")}
        required.update(*languages.values())
        for lang, texts in languages.items():
            for missing in sorted(required - texts.keys()):
                problems.append(f"{lang} 缺少 {missing}")
            for key, text in texts.items():
                kind, target, field_name = key.split(".")
                lines = text if field_name == "quest_desc" else [text]
                if kinds.get(target) != kind or field_name not in ("title", "quest_desc", "quest_subtitle"):
                    problems.append(f"{lang} 翻译引用无效 {key}")
                if not isinstance(lines, list) or not lines or not all(isinstance(line, str) for line in lines):
                    problems.append(f"{lang} 文本格式无效 {key}")
        for key, target in links.items():
            if target not in quests:
                problems.append(f"{key} 链接目标不存在 {target}")
        for key, deps in quests.items():
            for dependency in sorted(deps - quests.keys()):
                problems.append(f"{key} 缺少前置任务 {dependency}")
        if has_dependency_cycle(quests):
            problems.append("任务依赖成环")
    except (KeyError, ValueError, TypeError) as error:
        problems.append(f"{path.name} 任务数据错误 {error}")
    return CheckResult("quest-graph", not problems, f"{len(chapters)} chapters, {len(quests)} quests", problems)


def datapack_recipe_ids() -> dict[str, str]:
    identifiers: dict[str, str] = {}
    for path in (ROOT / "kubejs" / "data").rglob("recipes/**/*.json"):
        relative = path.relative_to(ROOT / "kubejs" / "data")
        namespace = relative.parts[0]
        rest = Path(*relative.parts[2:]).with_suffix("")
        identifiers.setdefault(f"{namespace}:{rest.as_posix()}", str(path.relative_to(ROOT)))
    return identifiers


def check_recipe_ids() -> CheckResult:
    problems: list[str] = []
    identifiers = datapack_recipe_ids()
    pattern = re.compile(r"\.id\(\s*(['\"])([^'\"]+)\1\s*\)")
    count = 0
    for directory in RECIPE_SOURCE_DIRS:
        base = ROOT / directory
        if not base.is_dir():
            continue
        for path in sorted(base.rglob("*.js")):
            for _, identifier in pattern.findall(path.read_text(encoding="utf-8")):
                count += 1
                origin = identifiers.get(identifier)
                if origin:
                    problems.append(
                        f"{path.relative_to(ROOT)}: {identifier} collides with {origin}"
                    )
                else:
                    identifiers[identifier] = str(path.relative_to(ROOT))
    return CheckResult(
        "recipe-ids", not problems, f"{count} scripted ids, {len(identifiers)} unique", problems
    )


def in_repo_mods() -> list[dict[str, object]]:
    manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
    return [mod for mod in manifest.get("mods", []) if mod.get("source") == "in-repo"]


def check_builds() -> CheckResult:
    mods = in_repo_mods()
    if not mods:
        return CheckResult("in-repo-build", True, "no in-repo mods")
    if shutil.which("gradle") is None:
        return CheckResult("in-repo-build", False, "gradle not found on PATH", [])

    command = ["gradle", "build", "--no-daemon"]
    if os.environ.get("DIMENSIONWORKS_SKIP_TESTS", "").lower() == "true":
        command.extend(["-x", "test"])
    code, output = run(command, ROOT)
    log = [f"$ {' '.join(command)}  (.)", *output]
    if code != 0:
        return CheckResult("in-repo-build", False, f"root Gradle build exited {code}", log)

    built: list[str] = []
    for mod in mods:
        project = ROOT / str(mod["project_path"])
        jar = project / "build" / "libs" / f"{mod['id']}-{mod['version']}.jar"
        if not jar.is_file():
            log.append(f"missing expected jar: {jar.relative_to(ROOT)}")
            return CheckResult("in-repo-build", False, f"{mod['id']}: jar not produced", log)
        built.append(jar.name)
    return CheckResult("in-repo-build", True, ", ".join(built), log)


def run_all(
    instance_dir: Path,
    *,
    skip_build: bool,
    verbose: bool,
    requested_version: str | None = None,
    dimension_complete: bool = False,
    major_bump: bool = False,
) -> tuple[bool, str]:
    started = time.monotonic()
    checks = [
        check_manifest,
        check_jei_tooltips,
        check_update_assets,
        check_shaderpack_manifest,
        lambda: check_pack_version(
            requested_version,
            dimension_complete=dimension_complete,
            major_bump=major_bump,
        ),
        lambda: check_instance(instance_dir),
        lambda: check_localization_overlay(instance_dir),
        check_json,
        check_kubejs_syntax,
        check_self_propagation,
        check_quest_graph,
        check_recipe_ids,
    ]
    results: list[CheckResult] = []
    for check in checks:
        result = check()
        results.append(result)
        if verbose:
            print(f"{'ok  ' if result.ok else 'FAIL'} {result.name}: {result.detail}")
        if not result.ok:
            return False, format_failure(result)

    if skip_build:
        if verbose:
            print("skip in-repo-build: requested by --skip-build")
    else:
        build_result = check_builds()
        results.append(build_result)
        if verbose:
            print(f"{'ok  ' if build_result.ok else 'FAIL'} {build_result.name}: {build_result.detail}")
        if not build_result.ok:
            return False, format_failure(build_result)

    elapsed = time.monotonic() - started
    build_summary = f"{len(in_repo_mods())} in-repo mods built" if not skip_build else "in-repo builds skipped"
    summary = f"{len(results)} checks, {build_summary}, {elapsed:.1f}s"
    return True, summary


def format_failure(result: CheckResult) -> str:
    lines = [f"step: {result.name}", f"detail: {result.detail or 'failed'}"]
    if result.log:
        lines.extend(tail(result.log))
    return "\n".join(lines)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verbose", action="store_true", help="print every step result")
    parser.add_argument("--skip-build", action="store_true", help="skip in-repo mod builds")
    parser.add_argument("--version", default=None, help="requested x.x.x pack version")
    parser.add_argument(
        "--dimension-complete",
        action="store_true",
        help="allow the minor version to increase after a dimension is completed",
    )
    parser.add_argument(
        "--major-bump",
        action="store_true",
        help="allow a major version increase only when explicitly requested",
    )
    parser.add_argument(
        "--instance-dir",
        type=Path,
        default=DEFAULT_INSTANCE_DIR,
        help="game instance root containing config/ (default: %(default)s)",
    )
    args = parser.parse_args()

    ok, message = run_all(
        args.instance_dir.expanduser().resolve(),
        skip_build=args.skip_build,
        verbose=args.verbose,
        requested_version=args.version,
        dimension_complete=args.dimension_complete,
        major_bump=args.major_bump,
    )
    if not ok:
        print("PACK-HOOK FAIL")
        print(message)
        return 1
    print(f"PACK-HOOK OK: {message}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
