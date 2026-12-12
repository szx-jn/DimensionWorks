#!/usr/bin/env python3
"""Draw the DimensionWorks creative-tab emblem as a small transparent pixel icon."""
from __future__ import annotations

import struct
import zlib
from pathlib import Path


SIZE = 64
TRANSPARENT = (0, 0, 0, 0)
COLORS = {
    "iron": (27, 36, 40, 255),
    "iron_light": (71, 83, 81, 255),
    "brass": (177, 119, 63, 255),
    "brass_light": (224, 188, 112, 255),
    "teal": (55, 125, 118, 255),
    "teal_light": (123, 194, 159, 255),
    "rust": (177, 104, 75, 255),
}
pixels = [[TRANSPARENT for _ in range(SIZE)] for _ in range(SIZE)]


def polygon(points: list[tuple[int, int]], color: tuple[int, int, int, int]) -> None:
    ymin = max(0, min(y for _, y in points))
    ymax = min(SIZE - 1, max(y for _, y in points))
    for y in range(ymin, ymax + 1):
        crossings: list[float] = []
        for index, (x1, y1) in enumerate(points):
            x2, y2 = points[(index + 1) % len(points)]
            if y1 == y2 or y < min(y1, y2) or y >= max(y1, y2):
                continue
            crossings.append(x1 + (y - y1) * (x2 - x1) / (y2 - y1))
        crossings.sort()
        for start in range(0, len(crossings), 2):
            if start + 1 >= len(crossings):
                continue
            left = max(0, int(crossings[start] + 0.5))
            right = min(SIZE - 1, int(crossings[start + 1] + 0.5))
            for x in range(left, right + 1):
                pixels[y][x] = color


def rect(left: int, top: int, right: int, bottom: int,
         color: tuple[int, int, int, int]) -> None:
    for y in range(max(0, top), min(SIZE, bottom)):
        for x in range(max(0, left), min(SIZE, right)):
            pixels[y][x] = color


def ring(outer: list[tuple[int, int]], inner: list[tuple[int, int]],
         color: tuple[int, int, int, int]) -> None:
    polygon(outer, color)
    polygon(inner, COLORS["iron"])


def png_chunk(kind: bytes, payload: bytes) -> bytes:
    body = kind + payload
    return struct.pack(">I", len(payload)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)


# A cog silhouette around a square relay core, with four visible material feeds.
outer_gear = [
    (23, 1), (28, 1), (28, 6), (36, 6), (36, 1), (41, 1), (41, 8),
    (49, 8), (49, 15), (56, 15), (56, 23), (63, 23), (63, 28),
    (58, 28), (58, 36), (63, 36), (63, 41), (56, 41), (56, 49),
    (49, 49), (49, 56), (41, 56), (41, 63), (36, 63), (36, 58),
    (28, 58), (28, 63), (23, 63), (23, 56), (15, 56), (15, 49),
    (8, 49), (8, 41), (1, 41), (1, 36), (6, 36), (6, 28),
    (1, 28), (1, 23), (8, 23), (8, 15), (15, 15), (15, 8), (23, 8),
]
inner_gear = [
    (24, 9), (29, 9), (29, 14), (35, 14), (35, 9), (40, 9), (40, 16),
    (48, 16), (48, 24), (55, 24), (55, 29), (50, 29), (50, 35),
    (55, 35), (55, 40), (48, 40), (48, 48), (40, 48), (40, 55),
    (35, 55), (35, 50), (29, 50), (29, 55), (24, 55), (24, 48),
    (16, 48), (16, 40), (9, 40), (9, 35), (14, 35), (14, 29),
    (9, 29), (9, 24), (16, 24), (16, 16), (24, 16),
]
polygon(outer_gear, COLORS["brass"])
polygon(inner_gear, COLORS["iron"])

# Four ports connect the housing to the center without filling its open corners.
rect(27, 13, 37, 23, COLORS["iron_light"])
rect(27, 41, 37, 51, COLORS["iron_light"])
rect(13, 27, 23, 37, COLORS["iron_light"])
rect(41, 27, 51, 37, COLORS["iron_light"])
rect(29, 13, 35, 21, COLORS["brass"])
rect(29, 43, 35, 51, COLORS["brass"])
rect(13, 29, 21, 35, COLORS["brass"])
rect(43, 29, 51, 35, COLORS["brass"])

# Layered square faces make the icon read as a relay mechanism rather than an orb.
polygon([(20, 20), (44, 20), (44, 44), (20, 44)], COLORS["brass_light"])
polygon([(23, 23), (41, 23), (41, 41), (23, 41)], COLORS["iron_light"])
polygon([(26, 26), (38, 26), (38, 38), (26, 38)], COLORS["teal"])
polygon([(29, 29), (35, 29), (35, 35), (29, 35)], COLORS["teal_light"])

# Corner fasteners and inspection marks use separate muted colors for small-scale contrast.
for x, y in ((18, 18), (42, 18), (18, 42), (42, 42)):
    rect(x, y, x + 3, y + 3, COLORS["rust"])
for x, y in ((27, 3), (37, 3), (58, 27), (58, 37), (27, 58), (37, 58), (3, 27), (3, 37)):
    rect(x, y, x + 3, y + 3, COLORS["brass_light"])

raw = b"".join(b"\x00" + bytes(channel for pixel in row for channel in pixel) for row in pixels)
png = (
    b"\x89PNG\r\n\x1a\n"
    + png_chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0))
    + png_chunk(b"IDAT", zlib.compress(raw, 9))
    + png_chunk(b"IEND", b"")
)
output = (
    Path(__file__).resolve().parents[1]
    / "mods/dimensionworks-cave-factory/src/main/resources/assets/dimensionworks_cave_factory/textures/item/dimensionworks_emblem.png"
)
output.parent.mkdir(parents=True, exist_ok=True)
output.write_bytes(png)
print(f"Wrote {output}")
