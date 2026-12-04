from __future__ import annotations

import concurrent.futures
import hashlib
import json
import urllib.request
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
ASSET_DIR = ROOT / "public" / "assets" / "metal_plate"
API_URL = "https://api.polyhaven.com/files/metal_plate"
MAPS = {
    "diffuse": ("Diffuse", "metal_plate_diff_1k.jpg"),
    "normal": ("nor_gl", "metal_plate_nor_gl_1k.jpg"),
    "roughness": ("Rough", "metal_plate_rough_1k.jpg"),
}


def download_one(item: tuple[str, tuple[str, str]], metadata: dict) -> dict:
    name, (map_name, filename) = item
    entry = metadata[map_name]["1k"]["jpg"]
    request = urllib.request.Request(
        entry["url"], headers={"User-Agent": "DimensionWorksPromo/1.0"}
    )
    with urllib.request.urlopen(request, timeout=60) as response:
        data = response.read()
    actual_md5 = hashlib.md5(data).hexdigest()
    if actual_md5 != entry["md5"]:
        raise RuntimeError(f"Checksum mismatch for {filename}")
    (ASSET_DIR / filename).write_bytes(data)
    return {
        "map": name,
        "file": filename,
        "url": entry["url"],
        "md5": actual_md5,
        "size_bytes": len(data),
    }


def main() -> None:
    ASSET_DIR.mkdir(parents=True, exist_ok=True)
    request = urllib.request.Request(
        API_URL, headers={"User-Agent": "DimensionWorksPromo/1.0"}
    )
    with urllib.request.urlopen(request, timeout=30) as response:
        metadata = json.load(response)
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as executor:
        downloads = list(executor.map(lambda item: download_one(item, metadata), MAPS.items()))

    (ASSET_DIR / "ATTRIBUTION.txt").write_text(
        "Material: metal_plate\n"
        "Source: https://polyhaven.com/a/metal_plate\n"
        "License: CC0 (Poly Haven asset license)\n"
        "Maps: 1K diffuse, OpenGL normal, and roughness JPG files.\n"
        "Downloaded and used as a material on original 3D models in this video.\n",
        encoding="utf-8",
    )
    (ASSET_DIR / "sources.json").write_text(
        json.dumps(downloads, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(f"Downloaded {len(downloads)} verified Poly Haven maps to {ASSET_DIR}")


if __name__ == "__main__":
    main()
