#!/usr/bin/env python3
import struct
import subprocess
import tempfile
import zlib
from pathlib import Path


OUT = Path("mods/dimensionworks-transfer/src/main/resources/assets/dimensionworks_transfer/textures/gui/destinations")
W, H = 108, 82
FRAMES = 6
CHARACTER = Path("scripts/assets/final_destination_character.png")

COLORS = {
    "sky": (18, 13, 39),
    "sky2": (35, 20, 72),
    "far": (53, 38, 91),
    "mid": (39, 28, 76),
    "near": (25, 20, 52),
    "shadow": (15, 15, 35),
    "light": (206, 190, 255),
    "flash": (244, 231, 255),
    "yellow": (246, 205, 72),
    "yellow_light": (255, 226, 112),
    "yellow_shadow": (193, 139, 43),
    "eye": (20, 44, 37),
    "iris": (80, 174, 112),
    "white": (245, 239, 202),
}


def png(path, pixels):
    raw = b"".join(b"\0" + bytes(channel for pixel in row for channel in pixel) for row in pixels)

    def chunk(name, data):
        return struct.pack(">I", len(data)) + name + data + struct.pack(">I", zlib.crc32(name + data) & 0xFFFFFFFF)

    path.write_bytes(
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">2I5B", W, H, 8, 2, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(raw, 9))
        + chunk(b"IEND", b"")
    )


def draw_frame(frame):
    image = [[COLORS["sky"] for _ in range(W)] for _ in range(H)]

    def rect(x1, y1, x2, y2, color):
        for y in range(max(0, y1), min(H, y2)):
            for x in range(max(0, x1), min(W, x2)):
                image[y][x] = color

    def polygon(points, color):
        ymin = max(0, min(y for _, y in points))
        ymax = min(H, max(y for _, y in points))
        for y in range(ymin, ymax):
            crossings = []
            for (x1, y1), (x2, y2) in zip(points, points[1:] + points[:1]):
                if (y1 <= y < y2) or (y2 <= y < y1):
                    crossings.append(round(x1 + (y - y1) * (x2 - x1) / (y2 - y1)))
            crossings.sort()
            for left, right in zip(crossings[::2], crossings[1::2]):
                rect(left, y, right + 1, y + 1, color)

    # A shifting violet storm band and a single lightning strike animate the sky.
    rect(0, 8 + frame % 2, W, 24 + frame % 2, COLORS["sky2"])
    if frame < 3:
        polygon([(77, 4), (82, 4), (76, 16), (83, 16), (70, 34), (74, 20), (68, 20)], COLORS["light"])
        polygon([(77, 7), (79, 7), (75, 16), (79, 16), (72, 27), (74, 18), (72, 18)], COLORS["flash"])
    else:
        polygon([(24, 7), (28, 7), (23, 17), (30, 17), (17, 34), (21, 21), (16, 21)], COLORS["light"])
        polygon([(24, 9), (26, 9), (22, 17), (26, 17), (19, 28), (21, 19), (20, 19)], COLORS["flash"])

    # Distant layered ridges.
    polygon([(0, 49), (13, 35), (21, 43), (34, 29), (45, 43), (58, 34),
             (73, 46), (88, 31), (107, 47), (107, 82), (0, 82)], COLORS["far"])
    polygon([(0, 59), (11, 48), (20, 55), (36, 39), (48, 53), (61, 43),
             (74, 58), (91, 40), (107, 57), (107, 82), (0, 82)], COLORS["mid"])

    # Sparse stars shimmer between lightning flashes.
    for x, y in ((9, 12), (52, 9), (97, 23), (42, 19), (91, 10)):
        if (x + y + frame) % 3:
            rect(x, y, x + 1, y + 1, COLORS["light"])
    return image


def composite_frame(frame, base, output, work):
    front = work / f"front-{frame}.png"
    front_draw = [
        "polygon 0,68 12,53 24,64 35,54 45,68 54,60 66,71 77,56 90,68 101,57 107,65 107,82 0,82",
        "polygon 0,74 12,62 21,71 32,61 41,74 52,66 64,77 78,63 89,75 101,64 107,70 107,82 0,82",
    ]
    subprocess.run([
        "magick", "-size", f"{W}x{H}", "xc:none",
        "-fill", "#191434", "-draw", front_draw[0],
        "-fill", "#0f0f23", "-draw", front_draw[1], str(front),
    ], check=True)
    lift = (0, -3, -7, -7, -3, 0)[frame]
    subprocess.run([
        "magick", str(base), CHARACTER,
        "-geometry", f"+35+{39 + lift}", "-compose", "over", "-composite",
        str(front), "-compose", "over", "-composite", str(output),
    ], check=True)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as temporary:
        work = Path(temporary)
        for frame in range(FRAMES):
            base = work / f"base-{frame}.png"
            png(base, draw_frame(frame))
            composite_frame(frame, base, OUT / f"final_destination_{frame}.png", work)


if __name__ == "__main__":
    main()
