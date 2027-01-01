#!/usr/bin/env python3
"""Generate the weathered industrial texture pass for DimensionWorks machines."""

from __future__ import annotations

import hashlib
import struct
import zlib
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
SIZE = 16
Pixel = tuple[int, int, int, int]


def shade(rgb: tuple[int, int, int], amount: int) -> tuple[int, int, int]:
    return tuple(max(0, min(255, value + amount)) for value in rgb)


def hash_byte(seed: bytes, x: int, y: int, channel: int = 0) -> int:
    digest = hashlib.blake2s(
        seed + bytes((x & 255, y & 255, channel & 255)), digest_size=1
    ).digest()
    return digest[0]


def write_png(path: Path, pixels: list[list[Pixel]]) -> None:
    def chunk(name: bytes, data: bytes) -> bytes:
        return (
            struct.pack(">I", len(data))
            + name
            + data
            + struct.pack(">I", zlib.crc32(name + data) & 0xFFFFFFFF)
        )

    rows = b"".join(
        b"\0" + bytes(channel for pixel in row for channel in pixel)
        for row in pixels
    )
    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(
        b"IHDR",
        struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0),
    )
    png += chunk(b"IDAT", zlib.compress(rows, level=9))
    png += chunk(b"IEND", b"")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(png)


def solid(rgb: tuple[int, int, int]) -> list[list[Pixel]]:
    return [[(*rgb, 255) for _ in range(SIZE)] for _ in range(SIZE)]


def steel_panel() -> list[list[Pixel]]:
    base = (39, 48, 48)
    pixels = solid(base)
    seed = b"dimensionworks-weathered-steel"
    for y in range(SIZE):
        for x in range(SIZE):
            wear = hash_byte(seed, x, y) % 13 - 6
            color = shade(base, wear)
            if x in (0, 15) or y in (0, 15):
                color = (20, 27, 28)
            elif y in (1, 14):
                color = shade((61, 71, 68), wear // 2)
            elif y == 8:
                color = (28, 35, 35)
            if (x, y) in {(2, 2), (13, 2), (2, 13), (13, 13)}:
                color = (122, 125, 112)
            elif (x, y) in {(3, 2), (12, 2), (2, 3), (13, 3), (3, 13), (12, 13)}:
                color = (34, 41, 40)
            if (x, y) in {(5, 4), (6, 4), (9, 11), (10, 11), (11, 10)}:
                color = (86, 91, 80)
            if (x, y) in {(5, 5), (10, 10)}:
                color = (31, 39, 39)
            pixels[y][x] = (*color, 255)
    return pixels


def brass_panel() -> list[list[Pixel]]:
    base = (112, 76, 42)
    pixels = solid(base)
    seed = b"dimensionworks-oxidized-brass"
    for y in range(SIZE):
        for x in range(SIZE):
            wear = hash_byte(seed, x, y) % 17 - 8
            color = shade(base, wear)
            if x in (0, 15) or y in (0, 15):
                color = (48, 39, 29)
            elif y == 1:
                color = (169, 128, 70)
            elif y == 14:
                color = (79, 57, 34)
            elif x in (4, 11) and y not in (2, 13):
                color = shade((132, 93, 49), wear // 2)
            if (x, y) in {(2, 2), (13, 2), (2, 13), (13, 13)}:
                color = (194, 155, 84)
            if (x, y) in {(6, 4), (7, 4), (10, 9), (11, 9), (5, 12)}:
                color = (64, 86, 68)
            pixels[y][x] = (*color, 255)
    return pixels


def signal_glass() -> list[list[Pixel]]:
    background = (19, 48, 48)
    pixels = solid(background)
    seed = b"dimensionworks-teal-signal"
    for y in range(SIZE):
        for x in range(SIZE):
            color = shade(background, hash_byte(seed, x, y) % 7 - 3)
            if x in (0, 15) or y in (0, 15):
                color = (10, 28, 31)
            elif x in (1, 14) or y in (1, 14):
                color = (34, 82, 76)
            if 3 <= y <= 5 and 3 <= x <= 12:
                color = (42, 130, 116) if y == 3 else (30, 93, 87)
            if 4 <= y <= 5 and 4 <= x <= 11:
                color = (89, 185, 153) if x in (4, 5, 10, 11) else (66, 159, 137)
            if (x, y) in {(4, 10), (5, 10), (10, 10), (11, 10)}:
                color = (178, 143, 76)
            pixels[y][x] = (*color, 255)
    return pixels


def memory_front(tier: int, accent: tuple[int, int, int]) -> list[list[Pixel]]:
    dark = (20, 29, 31)
    body = (58, 72, 73)
    pixels = solid(dark)
    for y in range(SIZE):
        for x in range(SIZE):
            color = dark
            if 1 <= x <= 14 and 1 <= y <= 13:
                color = shade(body, hash_byte(b"memory-drive", x, y, tier) % 9 - 4)
            if x in (1, 14) or y in (1, 13):
                color = (30, 39, 40)
            if 3 <= x <= 12 and 3 <= y <= 11:
                color = (27, 40, 41)
            # Read channels stay dark and legible; each tier gains one more lane.
            lane_count = min(5, tier)
            for lane in range(lane_count):
                lane_x = 4 + lane * 2
                if lane_x <= 12 and y in (4, 5, 7, 8, 10):
                    color = (81, 96, 91) if x == lane_x else color
            if y == 2 and 4 <= x <= 11:
                color = accent
            if y == 12 and x in (4, 6, 8, 10, 12):
                color = (151, 119, 66)
            if x == 13 and 3 <= y <= 5:
                color = accent
            pixels[y][x] = (*color, 255)
    return pixels


def unpacker_chamber() -> list[list[Pixel]]:
    pixels = solid((18, 34, 36))
    for y in range(SIZE):
        for x in range(SIZE):
            color = (18, 34, 36)
            if x in (0, 1, 14, 15) or y in (0, 1, 14, 15):
                color = (27, 37, 37)
            if x in (2, 13):
                color = (121, 94, 53)
            if 3 <= x <= 12 and 3 <= y <= 12:
                color = (35, 80, 77)
            if 5 <= x <= 10 and 4 <= y <= 11:
                color = (42, 121, 112)
            if x in (6, 9) and 5 <= y <= 10:
                color = (78, 176, 145)
            if x == 7 and 5 <= y <= 10:
                color = (175, 139, 72)
            if y in (4, 11) and 5 <= x <= 10:
                color = (19, 54, 54)
            pixels[y][x] = (*color, 255)
    return pixels


def generate() -> None:
    block_roots = [
        ROOT / f"mods/{module}/src/main/resources/assets/{namespace}/textures/block"
        for module, namespace in (
            ("dimensionworks-mek-stress", "dimensionworks_mek_stress"),
            ("dimensionworks-rpm-limit", "dimensionworks_rpm_limit"),
            ("dimensionworks-transfer", "dimensionworks_transfer"),
        )
    ]
    machine_textures = {
        "machine_steel.png": steel_panel(),
        "machine_brass.png": brass_panel(),
        "machine_signal.png": signal_glass(),
    }
    for directory in block_roots:
        for filename, pixels in machine_textures.items():
            write_png(directory / filename, pixels)
    transfer = block_roots[2]
    for filename, pixels in (
        ("dispatch_terminal_frame.png", machine_textures["machine_steel.png"]),
        ("dispatch_terminal_brass.png", machine_textures["machine_brass.png"]),
        ("dispatch_terminal_signal.png", machine_textures["machine_signal.png"]),
    ):
        write_png(transfer / filename, pixels)

    mek = block_roots[0]
    drive_accents = {
        1: (177, 124, 58),
        2: (74, 133, 102),
        3: (66, 154, 169),
        4: (126, 106, 169),
        5: (207, 166, 83),
    }
    for tier, accent in drive_accents.items():
        write_png(mek / f"memory_drive_ddr{tier}_front.png", memory_front(tier, accent))
    write_png(mek / "unpacker_chamber.png", unpacker_chamber())


if __name__ == "__main__":
    generate()
