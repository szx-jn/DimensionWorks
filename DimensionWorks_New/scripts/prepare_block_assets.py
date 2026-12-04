from __future__ import annotations

import argparse
import json
import shutil
import zipfile
from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]
REPOSITORY_ROOT = PROJECT_ROOT.parent
VANILLA_TEXTURES = (
    "grass_block_top",
    "grass_block_side",
    "dirt",
    "stone",
    "cobblestone",
    "andesite",
    "coal_ore",
    "iron_ore",
    "copper_ore",
    "redstone_ore",
    "raw_iron_block",
    "raw_copper_block",
    "copper_block",
    "amethyst_block",
    "oak_planks",
    "oak_log",
    "oak_leaves",
    "farmland",
    "wheat_stage0",
    "wheat_stage7",
    "glass",
    "obsidian",
    "nether_portal",
    "netherrack",
    "nether_bricks",
    "blackstone",
    "end_stone",
    "purpur_block",
    "sandstone",
    "stone_bricks",
    "glowstone",
    "redstone_lamp",
    "redstone_lamp_on",
    "lava_still",
)


def first_existing(candidates: list[Path], label: str) -> Path:
    for candidate in candidates:
        if candidate.is_file():
            return candidate
    tried = "\n".join(f"  - {candidate}" for candidate in candidates)
    raise FileNotFoundError(f"Could not find the {label} asset archive. Tried:\n{tried}")


def texture_archives() -> dict[str, Path]:
    gradle_cache = Path.home() / ".gradle" / "caches" / "modules-2" / "files-2.1" / "maven.modrinth"
    local_maven = Path.home() / "Desktop" / "project" / "mcmods" / "local-maven-repo"
    create_local = (
        local_maven
        / "com" / "simibubi" / "create" / "create-1.21.1" / "6.0.10-280"
        / "create-1.21.1-6.0.10-280.jar"
    )
    candidates = {
        "minecraft": [
            REPOSITORY_ROOT / "mods" / "dimensionworks-cave-factory" / "build" / "moddev" / "artifacts"
            / "neoforge-21.1.267-client-extra-aka-minecraft-resources.jar",
        ],
        "create": [
            create_local,
            *sorted((gradle_cache / "create" / "UjX6dr61").rglob("create-UjX6dr61.jar")),
        ],
        "mekanism": [
            *sorted((gradle_cache / "mekanism" / "5KzzycBT").rglob("mekanism-5KzzycBT.jar")),
        ],
        "ae2": [
            *sorted((gradle_cache / "ae2" / "7Ac6mXbf").rglob("ae2-7Ac6mXbf.jar")),
        ],
    }
    return {namespace: first_existing(paths, namespace) for namespace, paths in candidates.items()}


def copy_archive_textures(
    archive: Path,
    namespace: str,
    destination: Path,
    selected_names: set[str] | None = None,
) -> list[str]:
    copied: list[str] = []
    prefix = f"assets/{namespace}/textures/block/"
    with zipfile.ZipFile(archive) as source:
        for member in source.infolist():
            if not member.filename.startswith(prefix) or not member.filename.endswith(".png"):
                continue
            if selected_names is not None and Path(member.filename).stem not in selected_names:
                continue
            relative_path = Path(member.filename).relative_to("assets")
            target = destination / relative_path
            target.parent.mkdir(parents=True, exist_ok=True)
            with source.open(member) as src, target.open("wb") as out:
                shutil.copyfileobj(src, out)
            copied.append(relative_path.as_posix())
    return copied


def copy_project_textures(destination: Path) -> list[str]:
    copied: list[str] = []
    modules = (
        "dimensionworks-cave-factory",
        "dimensionworks-mek-stress",
        "dimensionworks-transfer",
    )
    for module in modules:
        assets = REPOSITORY_ROOT / "mods" / module / "src" / "main" / "resources" / "assets"
        if not assets.is_dir():
            continue
        for source in assets.rglob("textures/block/*.png"):
            target = destination / source.relative_to(assets)
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(source, target)
            copied.append(source.relative_to(assets).as_posix())
    return copied


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--minecraft-jar", type=Path)
    parser.add_argument("--create-jar", type=Path)
    parser.add_argument("--mekanism-jar", type=Path)
    parser.add_argument("--ae2-jar", type=Path)
    args = parser.parse_args()

    defaults = texture_archives()
    archives = {
        "minecraft": (args.minecraft_jar or defaults["minecraft"]).expanduser().resolve(),
        "create": (args.create_jar or defaults["create"]).expanduser().resolve(),
        "mekanism": (args.mekanism_jar or defaults["mekanism"]).expanduser().resolve(),
        "ae2": (args.ae2_jar or defaults["ae2"]).expanduser().resolve(),
    }
    destination = PROJECT_ROOT / "public" / "assets" / "block-atlas"
    destination.mkdir(parents=True, exist_ok=True)

    copied = {
        "minecraft": copy_archive_textures(
            archives["minecraft"], "minecraft", destination, set(VANILLA_TEXTURES)
        ),
        "create": copy_archive_textures(archives["create"], "create", destination),
        "mekanism": copy_archive_textures(archives["mekanism"], "mekanism", destination),
        "ae2": copy_archive_textures(archives["ae2"], "ae2", destination),
        "dimensionworks": copy_project_textures(destination),
    }
    missing_vanilla = set(VANILLA_TEXTURES) - {Path(name).stem for name in copied["minecraft"]}
    if missing_vanilla:
        raise RuntimeError(f"Minecraft resource archive is missing: {', '.join(sorted(missing_vanilla))}")

    (destination / "source-index.json").write_text(
        json.dumps(
            {
                "description": "Local rendering inputs extracted from installed game and mod archives.",
                "archives": {namespace: str(path) for namespace, path in archives.items()},
                "copied": {namespace: len(files) for namespace, files in copied.items()},
            },
            ensure_ascii=False,
            indent=2,
        ) + "\n",
        encoding="utf-8",
    )
    print("Prepared local block textures:")
    for namespace, files in copied.items():
        print(f"  {namespace}: {len(files)} textures")


if __name__ == "__main__":
    main()
