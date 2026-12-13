#!/usr/bin/env python3
"""Keep the unpacker Blockbench source and shipped Java model in sync."""
from __future__ import annotations

import json
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MODULE = ROOT / "mods/dimensionworks-mek-stress"
SOURCE = MODULE / "blockbench/matter_ball_unpacker.bbmodel"
TARGET = MODULE / "src/main/resources/assets/dimensionworks_mek_stress/models/block/matter_ball_unpacker.json"
NAMESPACE = "dimensionworks_mek_stress"
NAMESPACE_UUID = uuid.UUID("f180bcbe-6721-50d8-96bb-2ac9540d3188")


def box_uv(a: list[float], b: list[float]) -> dict[str, dict[str, object]]:
    x, y, z = (b[i] - a[i] for i in range(3))
    dimensions = {
        "north": (x, y),
        "east": (z, y),
        "south": (x, y),
        "west": (z, y),
        "up": (x, z),
        "down": (x, z),
    }
    return {face: {"uv": [0, 0, u, v]} for face, (u, v) in dimensions.items()}


def main() -> None:
    source = json.loads(SOURCE.read_text())
    target = json.loads(TARGET.read_text())

    source_elements = source["elements"]
    target_elements = target["elements"]
    chamber = next(element for element in source_elements if element["name"] == "recovery_chamber")
    chamber["faces"]["north"]["texture"] = 3
    game_chamber = next(element for element in target_elements if element["name"] == "recovery_chamber")
    game_chamber["faces"]["north"]["texture"] = "#3"

    additions = [
        ("feed_roller_1", [3.1, 4.0, 0.6], [4.9, 4.45, 1.15], 1),
        ("feed_roller_2", [3.1, 4.0, 1.85], [4.9, 4.45, 2.4], 0),
        ("feed_roller_3", [3.1, 4.0, 3.1], [4.9, 4.45, 3.65], 1),
        ("press_ram", [7.25, 10.7, 7.25], [8.75, 13.15, 8.75], 0),
        ("press_ram_collar", [6.5, 12.45, 6.5], [9.5, 12.95, 9.5], 1),
        ("press_ram_cap", [6, 13.2, 6], [10, 14.2, 10], 0),
        ("pressure_indicator", [7, 14.2, 7.5], [9, 14.8, 8.5], 2),
    ]
    existing = {element["name"] for element in source_elements}
    for name, lower, upper, texture_index in additions:
        if name in existing:
            continue
        element_id = str(uuid.uuid5(NAMESPACE_UUID, name))
        source_faces = box_uv(lower, upper)
        game_faces = {face: {**face_data, "texture": f"#{texture_index}"}
                      for face, face_data in source_faces.items()}
        source_elements.append({
            "name": name,
            "box_uv": False,
            "render_order": "default",
            "rescale": False,
            "locked": False,
            "shade_direction_override": "",
            "light_emission": 0,
            "export": True,
            "scope": 0,
            "allow_mirror_modeling": True,
            "from": lower,
            "to": upper,
            "autouv": 0,
            "color": 0,
            "origin": [0, 0, 0],
            "faces": {face: {**uv, "texture": texture_index}
                      for face, uv in source_faces.items()},
            "type": "cube",
            "uuid": element_id,
        })
        target_elements.append({
            "name": name,
            "from": lower,
            "to": upper,
            "faces": game_faces,
        })
        source["outliner"].append(element_id)

    if not any(texture.get("id") == "unpacker_chamber" for texture in source["textures"]):
        source["textures"].append({
            "name": "unpacker_chamber",
            "path": "../src/main/resources/assets/dimensionworks_mek_stress/textures/block/unpacker_chamber.png",
            "folder": "block",
            "namespace": NAMESPACE,
            "id": "unpacker_chamber",
            "group": "",
            "scope": 0,
            "width": 16,
            "height": 16,
            "uv_width": 16,
            "uv_height": 16,
            "particle": False,
            "use_as_default": False,
            "layers_enabled": False,
            "sync_to_project": "",
            "file_format": "png",
            "render_mode": "default",
            "render_sides": "auto",
            "wrap_mode": "limited",
            "pbr_channel": "color",
            "fps": 7,
            "force_translucent": False,
            "frame_time": 1,
            "frame_order_type": "loop",
            "frame_order": "",
            "frame_interpolate": False,
            "visible": True,
            "internal": True,
            "saved": True,
            "uuid": str(uuid.uuid5(NAMESPACE_UUID, "texture-unpacker-chamber")),
        })
    for index, texture in enumerate(source["textures"][:3]):
        texture["path"] = f"../src/main/resources/assets/{NAMESPACE}/textures/block/{texture['name']}.png"
        texture["saved"] = True

    target["textures"]["3"] = f"{NAMESPACE}:block/unpacker_chamber"
    source["elements"] = source_elements
    target["elements"] = target_elements
    SOURCE.write_text(json.dumps(source, ensure_ascii=False, separators=(",", ":")) + "\n")
    TARGET.write_text(json.dumps(target, ensure_ascii=False, indent=2) + "\n")


if __name__ == "__main__":
    main()
