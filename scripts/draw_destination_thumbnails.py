#!/usr/bin/env python3
"""Generate 108x82 RGBA destination thumbnails for DimensionWorks Transfer.

Uses only the Python standard library (no Pillow/numpy required).
"""
from __future__ import annotations

import argparse
import math
from pathlib import Path
import random
import struct
import zlib

WIDTH = 108
HEIGHT = 82

ROOT = Path(__file__).resolve().parents[1]
DEST_DIR = (
    ROOT
    / "mods/dimensionworks-transfer/src/main/resources/assets"
    / "dimensionworks_transfer/textures/gui/destinations"
)

BAYER4 = (
    (0, 8, 2, 10),
    (12, 4, 14, 6),
    (3, 11, 1, 9),
    (15, 7, 13, 5),
)

OBSIDIAN = (14, 20, 27)
BRASS = (208, 165, 71)
BRASS_HI = (242, 212, 134)
BRASS_LO = (96, 74, 38)


def clamp(v: float, lo: int = 0, hi: int = 255) -> int:
    return lo if v < lo else hi if v > hi else int(v)


def mix(c0: tuple[int, int, int], c1: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    t = 0.0 if t < 0.0 else 1.0 if t > 1.0 else t
    return (
        clamp(c0[0] + (c1[0] - c0[0]) * t),
        clamp(c0[1] + (c1[1] - c0[1]) * t),
        clamp(c0[2] + (c1[2] - c0[2]) * t),
    )


def encode_png(w: int, h: int, rgba: bytearray) -> bytes:
    def chunk(tag: bytes, data: bytes) -> bytes:
        return (
            struct.pack(">I", len(data))
            + tag
            + data
            + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
        )

    stride = w * 4
    raw = bytearray((stride + 1) * h)
    for y in range(h):
        row_off = y * (stride + 1)
        raw[row_off] = 0
        src_off = y * stride
        raw[row_off + 1 : row_off + 1 + stride] = rgba[src_off : src_off + stride]
    ihdr = struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", ihdr)
        + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
        + chunk(b"IEND", b"")
    )


class Canvas:
    def __init__(self, w: int = WIDTH, h: int = HEIGHT) -> None:
        self.w = w
        self.h = h
        self.buf = bytearray(w * h * 4)
        for i in range(3, len(self.buf), 4):
            self.buf[i] = 255

    def px(self, x: int, y: int, color: tuple[int, int, int], alpha: int = 255) -> None:
        if x < 0 or x >= self.w or y < 0 or y >= self.h or alpha <= 0:
            return
        idx = (y * self.w + x) * 4
        if alpha >= 255:
            self.buf[idx] = color[0]
            self.buf[idx + 1] = color[1]
            self.buf[idx + 2] = color[2]
            self.buf[idx + 3] = 255
            return
        inv = 255 - alpha
        self.buf[idx] = (color[0] * alpha + self.buf[idx] * inv) // 255
        self.buf[idx + 1] = (color[1] * alpha + self.buf[idx + 1] * inv) // 255
        self.buf[idx + 2] = (color[2] * alpha + self.buf[idx + 2] * inv) // 255
        self.buf[idx + 3] = 255

    def rect(self, x0: int, y0: int, x1: int, y1: int, color: tuple[int, int, int], alpha: int = 255) -> None:
        xa = max(0, min(x0, x1))
        xb = min(self.w - 1, max(x0, x1))
        ya = max(0, min(y0, y1))
        yb = min(self.h - 1, max(y0, y1))
        for y in range(ya, yb + 1):
            for x in range(xa, xb + 1):
                self.px(x, y, color, alpha)

    def grad_v(
        self,
        y0: int,
        y1: int,
        c0: tuple[int, int, int],
        c1: tuple[int, int, int],
        dither: bool = True,
        x0: int = 0,
        x1: int = WIDTH - 1,
    ) -> None:
        span = max(1, y1 - y0)
        for y in range(max(0, y0), min(self.h - 1, y1) + 1):
            base_t = (y - y0) / span
            for x in range(max(0, x0), min(self.w - 1, x1) + 1):
                t = base_t
                if dither:
                    t += (BAYER4[y & 3][x & 3] - 7.5) / (16.0 * max(6, span))
                self.px(x, y, mix(c0, c1, t))

    def line(
        self,
        x0: int,
        y0: int,
        x1: int,
        y1: int,
        color: tuple[int, int, int],
        alpha: int = 255,
        thick: int = 1,
    ) -> None:
        steps = max(abs(x1 - x0), abs(y1 - y0), 1)
        r = thick // 2
        for i in range(steps + 1):
            t = i / steps
            cx = round(x0 + (x1 - x0) * t)
            cy = round(y0 + (y1 - y0) * t)
            if thick <= 1:
                self.px(cx, cy, color, alpha)
            else:
                self.rect(cx - r, cy - r, cx + r, cy + r, color, alpha)

    def poly(self, pts: list[tuple[float, float]], color: tuple[int, int, int], alpha: int = 255) -> None:
        if len(pts) < 3:
            return
        ymin = max(0, int(math.floor(min(p[1] for p in pts))))
        ymax = min(self.h - 1, int(math.ceil(max(p[1] for p in pts))))
        for y in range(ymin, ymax + 1):
            scan_y = y + 0.5
            xs: list[float] = []
            for (x1, y1), (x2, y2) in zip(pts, pts[1:] + pts[:1]):
                if (y1 <= scan_y < y2) or (y2 <= scan_y < y1):
                    xs.append(x1 + (scan_y - y1) * (x2 - x1) / (y2 - y1))
            xs.sort()
            for left, right in zip(xs[::2], xs[1::2]):
                xa = max(0, int(math.ceil(left - 0.5)))
                xb = min(self.w - 1, int(math.floor(right - 0.5)))
                for x in range(xa, xb + 1):
                    self.px(x, y, color, alpha)

    def ellipse(
        self,
        cx: float,
        cy: float,
        rx: float,
        ry: float,
        color: tuple[int, int, int],
        alpha: int = 255,
    ) -> None:
        if rx <= 0 or ry <= 0:
            return
        for y in range(max(0, int(cy - ry - 1)), min(self.h - 1, int(cy + ry + 1)) + 1):
            for x in range(max(0, int(cx - rx - 1)), min(self.w - 1, int(cx + rx + 1)) + 1):
                if ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1.0:
                    self.px(x, y, color, alpha)

    def ring(
        self,
        cx: float,
        cy: float,
        r_in: float,
        r_out: float,
        color: tuple[int, int, int],
        alpha: int = 255,
    ) -> None:
        for y in range(max(0, int(cy - r_out - 1)), min(self.h - 1, int(cy + r_out + 1)) + 1):
            for x in range(max(0, int(cx - r_out - 1)), min(self.w - 1, int(cx + r_out + 1)) + 1):
                d = math.hypot(x - cx, y - cy)
                if r_in <= d <= r_out:
                    self.px(x, y, color, alpha)

    def glow(
        self,
        cx: float,
        cy: float,
        radius: float,
        color: tuple[int, int, int],
        peak_alpha: int = 140,
    ) -> None:
        if radius <= 0:
            return
        for y in range(max(0, int(cy - radius)), min(self.h - 1, int(cy + radius)) + 1):
            for x in range(max(0, int(cx - radius)), min(self.w - 1, int(cx + radius)) + 1):
                d = math.hypot(x - cx, y - cy)
                if d < radius:
                    falloff = (1.0 - d / radius) ** 2
                    self.px(x, y, color, int(peak_alpha * falloff))

    def stars(self, rng: random.Random, count: int, y_max: int, colors: list[tuple[int, int, int]]) -> None:
        for _ in range(count):
            x = rng.randrange(3, self.w - 3)
            y = rng.randrange(3, max(4, y_max))
            c = colors[rng.randrange(len(colors))]
            self.px(x, y, c, rng.randint(150, 255))
            if rng.random() < 0.22:
                self.px(x - 1, y, c, 90)
                self.px(x + 1, y, c, 90)
                self.px(x, y - 1, c, 90)
                self.px(x, y + 1, c, 90)

    def apply_viewport_frame(self, accent: tuple[int, int, int]) -> None:
        # Subtle inner top sheen & bottom depth vignette
        for x in range(2, self.w - 2):
            self.px(x, 2, (255, 255, 255), 34)
            self.px(x, self.h - 3, (0, 0, 0), 55)
        # Outer 1px obsidian rim
        self.rect(0, 0, self.w - 1, 0, OBSIDIAN)
        self.rect(0, self.h - 1, self.w - 1, self.h - 1, OBSIDIAN)
        self.rect(0, 0, 0, self.h - 1, OBSIDIAN)
        self.rect(self.w - 1, 0, self.w - 1, self.h - 1, OBSIDIAN)
        # Inner 1px bevelled brass + dimension accent rim
        hi = mix(BRASS, accent, 0.38)
        lo = mix(BRASS_LO, accent, 0.22)
        self.rect(1, 1, self.w - 2, 1, hi)
        self.rect(1, 1, 1, self.h - 2, hi)
        self.rect(1, self.h - 2, self.w - 2, self.h - 2, lo)
        self.rect(self.w - 2, 1, self.w - 2, self.h - 2, lo)
        # Corner rivets
        for rx, ry in ((2, 2), (self.w - 3, 2), (2, self.h - 3), (self.w - 3, self.h - 3)):
            self.px(rx, ry, BRASS_HI)


def draw_overworld() -> Canvas:
    c = Canvas()
    accent = (88, 215, 176)
    c.grad_v(0, 48, (30, 88, 128), (138, 226, 206))
    # Sun & warm atmospheric halo
    c.glow(81, 17, 22, (236, 253, 245), 130)
    c.ellipse(81, 17, 6, 6, (254, 249, 218))
    # Layered clouds
    for cx, cy, rx in ((25, 14, 13), (34, 15, 10), (58, 22, 11)):
        c.ellipse(cx, cy, rx, 3, (226, 249, 244), 205)
        c.ellipse(cx, cy - 1, rx - 3, 2, (255, 255, 255), 220)
    # Distant mountains
    c.poly([(0, 46), (16, 27), (33, 41), (51, 23), (71, 39), (90, 29), (108, 43), (108, 56), (0, 56)], (62, 122, 126))
    c.poly([(16, 27), (21, 33), (12, 33)], (218, 246, 242), 210)
    c.poly([(51, 23), (57, 30), (46, 30)], (218, 246, 242), 210)
    # Midground rolling hills
    c.poly([(0, 50), (22, 40), (49, 48), (79, 38), (108, 47), (108, 66), (0, 66)], (52, 156, 114))
    # Lake reflection
    c.grad_v(55, 79, (42, 142, 158), (24, 86, 112), x0=44, x1=106)
    for y, x0, x1 in ((59, 54, 92), (64, 62, 98), (70, 50, 88)):
        c.line(x0, y, x1, y, (167, 243, 208), 140)
    # Ruined portal arch on grassy peninsula
    c.poly([(0, 56), (34, 52), (56, 60), (45, 81), (0, 81)], (39, 124, 86))
    c.rect(24, 34, 27, 54, (33, 27, 46))
    c.rect(38, 34, 41, 54, (33, 27, 46))
    c.rect(24, 32, 41, 35, (33, 27, 46))
    c.rect(25, 36, 26, 52, (74, 62, 104))
    c.rect(39, 36, 40, 52, (74, 62, 104))
    # Portal membrane glow
    c.rect(28, 36, 37, 53, accent, 175)
    c.glow(33, 45, 11, (167, 243, 208), 145)
    # Foreground pines & grass highlights
    for tx, ty, h in ((11, 35, 26), (17, 41, 21), (96, 43, 24)):
        c.rect(tx - 1, ty + h - 5, tx + 1, ty + h, (78, 56, 38))
        for tier in range(3):
            w = 5 + tier * 2
            top = ty + tier * (h // 4)
            c.poly([(tx, top), (tx - w, top + h // 2), (tx + w, top + h // 2)], (26, 86, 62))
    for gx in range(4, 46, 4):
        c.line(gx, 57 + (gx % 3), gx + 1, 54 + (gx % 3), (110, 231, 183), 180)
    c.apply_viewport_frame(accent)
    return c


def draw_nether() -> Canvas:
    c = Canvas()
    accent = (255, 112, 72)
    c.grad_v(0, 62, (36, 10, 14), (132, 34, 22))
    # Netherrack cavern ceiling & weeping vines
    c.poly([(0, 0), (108, 0), (108, 17), (92, 12), (79, 23), (62, 10), (45, 21), (28, 9), (13, 19), (0, 13)], (74, 19, 22))
    for vx, vh in ((19, 16), (22, 11), (77, 19), (83, 12)):
        c.line(vx, 11, vx, 11 + vh, (190, 38, 64))
        c.px(vx, 11 + vh, (251, 113, 133))
    # Nether fortress bridge silhouette in mid-distance
    c.rect(24, 34, 86, 38, (46, 18, 26))
    for px in (30, 48, 66, 82):
        c.rect(px, 38, px + 3, 62, (40, 15, 22))
    for bx in range(26, 85, 4):
        c.rect(bx, 32, bx + 1, 33, (66, 26, 36))
    # Lava ocean with dithered heat bands
    c.grad_v(58, 81, (234, 88, 12), (254, 215, 102))
    for y, x0, x1 in ((61, 8, 98), (66, 18, 92), (72, 6, 101)):
        c.line(x0, y, x1, y, (255, 247, 214), 190)
    # Basalt columns & crimson fungi foreground
    c.poly([(0, 38), (15, 34), (21, 81), (0, 81)], (34, 32, 42))
    c.line(14, 36, 19, 80, (74, 72, 88))
    c.poly([(87, 30), (108, 25), (108, 81), (83, 81)], (34, 32, 42))
    c.line(88, 32, 85, 80, (74, 72, 88))
    # Glowing shroomlight & embers
    c.glow(94, 46, 12, accent, 140)
    c.rect(92, 44, 96, 48, (253, 186, 116))
    rng = random.Random(404)
    c.stars(rng, 24, 56, [(253, 186, 116), (255, 112, 72), (254, 240, 138)])
    c.apply_viewport_frame(accent)
    return c


def draw_end() -> Canvas:
    c = Canvas()
    accent = (177, 138, 255)
    c.grad_v(0, 81, (8, 7, 18), (28, 18, 48))
    rng = random.Random(999)
    c.stars(rng, 42, 62, [(233, 213, 255), (192, 132, 252), (148, 163, 184)])
    # Nebula band
    c.glow(54, 26, 34, (126, 58, 242), 65)
    # End stone floating island
    c.poly([(14, 56), (36, 51), (72, 51), (94, 56), (82, 70), (54, 76), (26, 69)], (218, 214, 152))
    c.poly([(18, 58), (54, 62), (90, 58), (82, 70), (54, 76), (26, 69)], (168, 162, 108))
    # Obsidian pillars with End Crystals
    for px, top_y, w in ((25, 22, 6), (80, 26, 6)):
        c.rect(px, top_y, px + w, 55, (24, 19, 36))
        c.line(px + 1, top_y + 1, px + 1, 54, (58, 46, 86))
        cx = px + w // 2
        cy = top_y - 6
        c.glow(cx, cy, 10, (244, 114, 182), 140)
        c.poly([(cx, cy - 4), (cx + 4, cy), (cx, cy + 4), (cx - 4, cy)], (244, 114, 182))
        c.rect(cx - 1, cy - 1, cx + 1, cy + 1, (255, 255, 255))
    # Central exit portal pedestal & starfield gateway
    c.rect(45, 51, 63, 55, (52, 56, 68))
    c.rect(52, 41, 56, 51, (68, 72, 86))
    c.ellipse(54, 52, 8, 3, (12, 10, 24))
    c.ellipse(54, 52, 6, 2, accent, 180)
    c.apply_viewport_frame(accent)
    return c


def draw_twilight() -> Canvas:
    c = Canvas()
    accent = (165, 214, 83)
    c.grad_v(0, 56, (22, 34, 58), (74, 116, 104))
    # Twilight horizon amber-violet glow
    c.glow(54, 44, 34, (217, 179, 108), 80)
    # Canopy silhouette across top
    c.poly([(0, 0), (108, 0), (108, 22), (91, 17), (76, 25), (55, 16), (34, 24), (16, 16), (0, 22)], (18, 36, 38))
    # Giant twilight canopy tree on left
    c.rect(18, 22, 25, 68, (54, 44, 36))
    for rx, ry, w, h in ((21, 18, 20, 8), (13, 24, 14, 6), (31, 25, 15, 6)):
        c.ellipse(rx, ry, w, h, (34, 88, 68))
        c.ellipse(rx, ry - 2, w - 4, h - 2, (58, 132, 92))
    # Forest floor & winding enchanted stream
    c.poly([(0, 54), (42, 50), (74, 55), (108, 49), (108, 81), (0, 81)], (28, 72, 54))
    c.poly([(48, 53), (62, 53), (78, 81), (42, 81)], (45, 138, 148))
    c.line(55, 55, 61, 80, (165, 243, 252), 150)
    # Ancient mossy ruin pillars on right
    c.rect(78, 36, 82, 56, (72, 86, 78))
    c.rect(92, 40, 96, 56, (72, 86, 78))
    c.rect(76, 34, 98, 37, (88, 108, 92))
    # Fireflies & glowing ferns
    for fx, fy in ((36, 44), (47, 36), (67, 42), (86, 29), (63, 62), (31, 61)):
        c.glow(fx, fy, 5, accent, 150)
        c.px(fx, fy, (247, 254, 231))
    c.apply_viewport_frame(accent)
    return c


def draw_transit() -> Canvas:
    c = Canvas()
    accent = (89, 201, 255)
    c.grad_v(0, 81, (8, 14, 24), (18, 34, 52))
    rng = random.Random(2026)
    c.stars(rng, 34, 66, [(186, 230, 253), (125, 211, 252), (248, 250, 252)])
    # Personal void logistics deck perspective
    c.poly([(16, 61), (54, 51), (92, 61), (54, 73)], (42, 56, 68))
    c.poly([(16, 61), (54, 73), (54, 76), (16, 64)], (24, 33, 42))
    c.poly([(92, 61), (54, 73), (54, 76), (92, 64)], (32, 43, 54))
    # Brass & AE2 energy trim lines on platform
    c.line(18, 61, 54, 52, BRASS)
    c.line(90, 61, 54, 52, BRASS)
    c.line(18, 61, 54, 72, accent)
    c.line(90, 61, 54, 72, accent)
    # Central antenna dispatch terminal
    c.rect(50, 50, 58, 60, (58, 74, 84))
    c.rect(51, 51, 57, 59, BRASS)
    c.rect(52, 53, 56, 58, (18, 42, 56))
    c.rect(53, 41, 55, 50, (92, 114, 126))
    c.line(48, 44, 60, 44, BRASS_HI)
    c.line(50, 47, 58, 47, accent)
    # Ascending sky-column beam & orbiting parcel silhouette
    c.glow(54, 36, 18, accent, 130)
    c.rect(52, 4, 56, 40, accent, 95)
    c.rect(53, 4, 55, 40, (240, 249, 255), 185)
    c.ellipse(54, 24, 5, 5, (255, 255, 255), 220)
    c.apply_viewport_frame(accent)
    return c


def draw_other() -> Canvas:
    c = Canvas()
    accent = (148, 163, 184)
    c.grad_v(0, 81, (14, 18, 28), (34, 42, 58))
    rng = random.Random(77)
    c.stars(rng, 36, 76, [(226, 232, 240), (148, 163, 184), (253, 230, 138)])
    cx, cy = 54, 41
    c.glow(cx, cy, 28, (96, 165, 250), 80)
    # Concentric brass & starlight astrolabe rings
    c.ring(cx, cy, 24, 26, BRASS, 210)
    c.ring(cx, cy, 17, 18, accent, 185)
    c.ring(cx, cy, 10, 11, BRASS_HI, 220)
    # Cardinal ticks
    for dx, dy in ((0, -28), (0, 28), (-28, 0), (28, 0)):
        c.rect(cx + dx - 1, cy + dy - 1, cx + dx + 1, cy + dy + 1, BRASS_HI)
    # Central rotated cube/star core
    c.poly([(cx, cy - 7), (cx + 7, cy), (cx, cy + 7), (cx - 7, cy)], (186, 230, 253), 210)
    c.rect(cx - 2, cy - 2, cx + 2, cy + 2, (255, 255, 255))
    c.apply_viewport_frame(accent)
    return c


def draw_cave(kind: str) -> Canvas:
    palettes = {
        "magnetic_caves": ((12, 26, 44), (28, 66, 86), (75, 184, 255)),
        "primordial_caves": ((28, 52, 40), (84, 120, 64), (255, 200, 87)),
        "toxic_caves": ((28, 30, 34), (66, 84, 38), (145, 216, 78)),
        "abyssal_chasm": ((10, 18, 44), (24, 58, 98), (156, 123, 255)),
        "forlorn_hollows": ((18, 14, 30), (48, 32, 62), (84, 214, 197)),
        "candy_cavity": ((78, 34, 78), (192, 104, 144), (255, 111, 181)),
    }
    top, bottom, accent = palettes[kind]
    c = Canvas()
    c.grad_v(0, 81, top, bottom)
    rng = random.Random(sum(map(ord, kind)))
    c.stars(rng, 45, 74, [mix(bottom, (255, 255, 255), 0.35)])

    rock = mix(top, (0, 0, 0), 0.25)
    c.poly([(0, 0), (108, 0), (108, 15), (95, 11), (84, 22), (72, 9), (58, 14), (49, 7), (34, 20), (22, 10), (12, 24), (0, 15)], rock)

    if kind == "magnetic_caves":
        for x, h in ((8, 37), (25, 25), (78, 32), (93, 47)):
            c.rect(x, 77 - h, x + 9, 77, (54, 71, 79))
            c.rect(x + 1, 78 - h, x + 3, 75, (126, 154, 158))
        c.glow(54, 44, 22, accent, 95)
        c.rect(40, 34, 68, 62, (37, 49, 60))
        c.rect(43, 35, 49, 55, (75, 207, 218))
        c.rect(60, 35, 66, 55, (240, 95, 87))
        c.rect(43, 52, 66, 60, (170, 196, 192))
        c.rect(50, 35, 59, 50, (19, 42, 57))
        for x, y, col in ((46, 22, (122, 230, 240)), (61, 16, (255, 133, 111)), (53, 7, (154, 227, 231))):
            c.poly([(x, y - 4), (x + 4, y), (x, y + 4), (x - 4, y)], col)
        c.rect(3, 74, 104, 78, (34, 44, 49))
    elif kind == "primordial_caves":
        c.glow(54, 24, 28, accent, 90)
        c.poly([(0, 56), (17, 46), (29, 58), (43, 47), (66, 57), (84, 46), (108, 58), (108, 81), (0, 81)], (38, 71, 42))
        c.rect(19, 29, 24, 74, (96, 75, 46))
        for x, y, rx in ((20, 26, 18), (13, 35, 14), (29, 36, 15)):
            c.ellipse(x, y, rx, 8, (96, 153, 70))
        for x, y in ((50, 22), (83, 28), (91, 50)):
            c.rect(x - 2, y + 8, x + 2, 74, (124, 105, 66))
            c.poly([(x, y), (x + 7, y + 10), (x + 2, y + 17), (x - 6, y + 10)], (246, 180, 58))
            c.rect(x - 1, y + 4, x + 1, y + 11, (255, 223, 119))
        for x, y in ((41, 66), (69, 73), (97, 70)):
            c.poly([(x, y), (x - 12, y - 9), (x - 6, y - 11), (x, y - 3), (x + 6, y - 14), (x + 11, y - 11), (x + 3, y), (x, y + 7)], (127, 182, 81))
        c.rect(3, 76, 104, 78, (111, 138, 76))
    elif kind == "toxic_caves":
        c.poly([(0, 67), (20, 61), (36, 67), (66, 60), (93, 63), (108, 57), (108, 81), (0, 81)], (100, 128, 48))
        c.glow(49, 54, 24, accent, 95)
        c.rect(7, 69, 101, 72, (183, 218, 67))
        c.rect(37, 37, 61, 67, (52, 66, 62))
        c.rect(38, 38, 60, 42, (155, 172, 95))
        c.rect(40, 45, 58, 62, (218, 183, 61))
        c.ellipse(49, 53, 3, 3, (33, 39, 35))
        for pts in ([(48, 49), (43, 43), (54, 43)], [(45, 54), (39, 59), (42, 50)], [(52, 54), (59, 50), (57, 60)]):
            c.poly(pts, (33, 39, 35))
        for x, y in ((23, 42), (76, 37), (85, 52)):
            c.rect(x - 2, y - 3, x + 2, y + 3, (148, 170, 57))
            c.rect(x, y - 4, x, y + 4, (218, 240, 109))
        c.poly([(3, 48), (17, 36), (22, 66), (3, 70)], (84, 78, 61))
        c.poly([(88, 27), (105, 34), (105, 67), (91, 60)], (84, 78, 61))
    elif kind == "abyssal_chasm":
        for y in (28, 44, 62):
            c.line(5, y, 104, y, (34, 84, 128))
        c.poly([(0, 75), (13, 63), (30, 72), (55, 66), (80, 74), (99, 60), (108, 69), (108, 81), (0, 81)], (19, 39, 65))
        for x, y in ((18, 47), (83, 37), (91, 55)):
            c.rect(x, y, x + 2, 73, (30, 113, 135))
            c.poly([(x, y + 7), (x - 7, y + 2), (x - 3, y + 11), (x, y + 14)], (42, 156, 169))
        for x, y in ((36, 39), (48, 30), (60, 47)):
            c.glow(x, y, 11, accent, 110)
            c.rect(x - 1, y, x + 1, 71, (124, 112, 214))
            c.ellipse(x, y, 7, 4, (62, 220, 217))
            c.ellipse(x, y - 1, 3, 2, (224, 214, 255))
        for x, y in ((65, 17), (74, 27), (29, 22), (55, 12)):
            c.ellipse(x, y, 2, 2, (148, 197, 255))
            c.px(x, y, (13, 42, 74))
    elif kind == "forlorn_hollows":
        c.poly([(0, 74), (18, 61), (37, 72), (59, 65), (82, 71), (103, 60), (108, 81), (0, 81)], (33, 25, 41))
        for x, y in ((15, 29), (83, 23), (97, 39)):
            c.rect(x, y, x + 3, 75, (18, 15, 26))
            c.poly([(x, y + 13), (x - 9, y + 3), (x - 7, y + 15), (x, y + 22)], (18, 15, 26))
        c.poly([(37, 73), (40, 37), (47, 28), (54, 35), (61, 27), (69, 41), (73, 73)], (11, 11, 20))
        c.glow(55, 42, 14, accent, 95)
        c.rect(47, 41, 51, 43, (232, 221, 165))
        c.rect(60, 41, 64, 43, (232, 221, 165))
        for x, y in ((25, 52), (77, 58), (39, 18), (71, 14)):
            c.rect(x, y, x + 2, y + 1, accent)
        c.rect(4, 77, 103, 78, (80, 58, 93))
    else:
        c.poly([(0, 70), (20, 62), (39, 70), (62, 62), (83, 70), (108, 60), (108, 81), (0, 81)], (76, 43, 56))
        c.rect(8, 72, 99, 75, (162, 103, 212))
        for x, y in ((22, 33), (83, 23)):
            c.glow(x, y, 16, accent, 95)
            c.rect(x - 2, y, x + 2, 72, (248, 220, 188))
            c.ellipse(x, y, 12, 12, (248, 164, 178))
            c.ellipse(x, y, 8, 8, (255, 231, 181))
            c.ellipse(x, y, 4, 4, (219, 95, 143))
        for x, y, col in ((46, 49, (107, 222, 206)), (67, 42, (251, 216, 125)), (95, 58, (236, 156, 217))):
            c.poly([(x, y - 8), (x + 5, y), (x + 4, y + 16), (x - 4, y + 16), (x - 5, y)], col)
            c.rect(x - 1, y - 3, x, y + 13, (255, 239, 216))

    c.apply_viewport_frame(accent)
    return c


def draw_alex_overview() -> Canvas:
    """Dedicated subterranean cavern panorama embedding all 6 cave signature gems."""
    c = Canvas()
    accent = (56, 189, 248)
    c.grad_v(0, 81, (10, 19, 34), (24, 46, 66))
    rng = random.Random(1337)
    c.stars(rng, 40, 72, [(125, 211, 252), (253, 224, 71), (244, 114, 182)])
    # Cavern stalactite roof & floor
    c.poly([(0, 0), (108, 0), (108, 18), (94, 11), (81, 24), (66, 10), (54, 19), (40, 9), (26, 23), (12, 12), (0, 19)], (14, 24, 38))
    c.poly([(0, 66), (22, 58), (54, 63), (86, 57), (108, 65), (108, 81), (0, 81)], (18, 32, 46))
    # Central brass survey monolith with 6 cave crystals
    c.glow(54, 41, 28, accent, 105)
    c.rect(41, 22, 67, 63, (30, 42, 54))
    c.rect(42, 23, 66, 62, BRASS)
    c.rect(44, 25, 64, 60, (16, 28, 40))
    c.ring(54, 42, 12, 13, accent, 175)
    gem_colors = [
        (75, 184, 255),   # Magnetic
        (255, 200, 87),   # Primordial
        (145, 216, 78),   # Toxic
        (156, 123, 255),  # Abyssal
        (84, 214, 197),   # Forlorn
        (255, 111, 181),  # Candy
    ]
    for i, col in enumerate(gem_colors):
        angle = -math.pi / 2 + i * (math.pi / 3)
        gx = round(54 + math.cos(angle) * 13)
        gy = round(42 + math.sin(angle) * 13)
        c.glow(gx, gy, 5, col, 160)
        c.poly([(gx, gy - 3), (gx + 3, gy), (gx, gy + 3), (gx - 3, gy)], col)
        c.px(gx, gy, (255, 255, 255))
    # Flanking bioluminescent crystal clusters
    for bx, col in ((18, (75, 184, 255)), (25, (255, 200, 87)), (83, (145, 216, 78)), (91, (255, 111, 181))):
        c.poly([(bx, 42), (bx + 4, 63), (bx - 4, 63)], col)
        c.line(bx, 44, bx, 61, (255, 255, 255), 180)
    c.apply_viewport_frame(accent)
    return c


def build_all() -> dict[str, Canvas]:
    scenes: dict[str, Canvas] = {
        "overworld": draw_overworld(),
        "nether": draw_nether(),
        "end": draw_end(),
        "twilight": draw_twilight(),
        "transit": draw_transit(),
        "other": draw_other(),
        "alexscaves": draw_alex_overview(),
    }
    for cave in (
        "magnetic_caves",
        "primordial_caves",
        "toxic_caves",
        "abyssal_chasm",
        "forlorn_hollows",
        "candy_cavity",
    ):
        scenes[cave] = draw_cave(cave)
    return scenes


def write_contact_sheet(scenes: dict[str, Canvas], out_path: Path, scale: int = 3) -> None:
    cols = 4
    names = list(scenes.keys())
    rows = (len(names) + cols - 1) // cols
    pad = 8
    cell_w = WIDTH * scale
    cell_h = HEIGHT * scale
    sheet_w = cols * cell_w + (cols + 1) * pad
    sheet_h = rows * cell_h + (rows + 1) * pad
    sheet = Canvas(sheet_w, sheet_h)
    sheet.rect(0, 0, sheet_w - 1, sheet_h - 1, (10, 14, 20))
    for idx, name in enumerate(names):
        src = scenes[name]
        ox = pad + (idx % cols) * (cell_w + pad)
        oy = pad + (idx // cols) * (cell_h + pad)
        for y in range(HEIGHT):
            for x in range(WIDTH):
                s_idx = (y * WIDTH + x) * 4
                col = (src.buf[s_idx], src.buf[s_idx + 1], src.buf[s_idx + 2])
                sheet.rect(
                    ox + x * scale,
                    oy + y * scale,
                    ox + (x + 1) * scale - 1,
                    oy + (y + 1) * scale - 1,
                    col,
                )
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_bytes(encode_png(sheet_w, sheet_h, sheet.buf))


def main() -> None:
    parser = argparse.ArgumentParser(description="Draw 108x82 destination thumbnails.")
    parser.add_argument("--preview", type=Path, default=None, help="Optional 3x contact sheet PNG path.")
    args = parser.parse_args()

    DEST_DIR.mkdir(parents=True, exist_ok=True)
    scenes = build_all()
    for name, canvas in scenes.items():
        (DEST_DIR / f"{name}.png").write_bytes(encode_png(WIDTH, HEIGHT, canvas.buf))
    if args.preview is not None:
        write_contact_sheet(scenes, args.preview)
    print(f"Wrote {len(scenes)} destination thumbnails ({WIDTH}x{HEIGHT}) to {DEST_DIR}")


if __name__ == "__main__":
    main()
