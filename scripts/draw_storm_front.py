"""生成沿经度无缝衔接的裂隙风暴云墙、低云与云内闪电。"""

from math import cos, sin, tau
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw, ImageFilter

OUT = Path(__file__).resolve().parents[1] / 'mods/dimensionworks-transfer/src/main/resources/assets/dimensionworks_transfer/textures/environment'
W, H = 1024, 256
RNG = Random(5387)


def noise():
    # 在放大前把两侧像素复制到另一端，避免天空在正东方出现接缝。
    field = Image.new('L', (W, H), 128)
    for n, weight in [(16, .86), (32, .52), (64, .34), (128, .24), (256, .16), (512, .11)]:
        base = Image.new('L', (n, n // 4))
        base.putdata([RNG.randrange(256) for _ in range(n * n // 4)])
        border = Image.new('L', (n + 8, n // 4))
        for offset in (4, 4 - n, 4 + n):
            border.paste(base, (offset, 0))
        pad = 4 * W // n
        octave = border.resize((W + 2 * pad, H), Image.Resampling.BICUBIC).crop((pad, 0, pad + W, H))
        field = Image.blend(field, octave, weight)
    return field.load()


def color(t, palette):
    t = min(.999, max(0, t)) * (len(palette) - 1)
    i = int(t)
    return tuple(round(a + (b - a) * (t - i)) for a, b in zip(palette[i], palette[i + 1]))


def clouds():
    n, warp, fine = noise(), noise(), noise()
    far = Image.new('RGB', (W, H))
    near = Image.new('RGBA', (W, H))
    palette = [(12, 12, 27), (30, 22, 53), (66, 38, 98), (122, 54, 152),
               (190, 87, 185), (246, 149, 173), (255, 207, 169)]
    shadow = [(6, 9, 20), (16, 14, 34), (40, 26, 62), (74, 47, 101), (145, 71, 153)]
    for x in range(W):
        a = x * tau / W
        for y in range(H):
            h = y / H
            bend = (warp[x, y] - 128) * .20
            ox = (x + round(bend + 17 * sin(h * 9))) % W
            oy = max(0, min(H - 1, round(y + bend * .7)))
            density = (n[ox, oy] - 125) / 58
            detail = (fine[x, y] - 126) / 86
            ridge = abs(.43 - h + .047 * cos(a * 7) + .05 * density)
            light = .77 - 2.3 * ridge + .19 * cos(a * 4) + detail * .19 - abs(density) * .28
            rays = max(0, .78 - abs(h - .62) * 4) * (.36 + .1 * sin(a * 14 + h * 5))
            far.putpixel((x, y), color(round(max(rays, light) * 26) / 26, palette))
            shelf = .41 + .055 * sin(a * 6) + .047 * cos(a * 11) + .135 * density + .036 * detail - h
            opacity = min(252, max(0, round(250 * (shelf * 24 + .7))))
            shade = .19 + .28 * abs(density) + .12 * detail + .53 * max(0, 1 - shelf * 10)
            near.putpixel((x, y), (*color(round(shade * 17) / 17, shadow), opacity))
    far.save(OUT / 'storm_horizon.png')
    near.save(OUT / 'storm_shelf.png')


def discharge():
    mask = Image.new('L', (W, H))
    d = ImageDraw.Draw(mask)

    def branch(x, y, dx, dy, count, power):
        for _ in range(count):
            x2, y2 = x + dx + RNG.randint(-4, 4), y + dy + RNG.randint(-3, 3)
            d.line((x, y, x2, y2), power, 1)
            if power > 100 and RNG.random() < .22:
                branch(x2, y2, -dy, dx, 5, power // 2)
            x, y = x2, y2

    for x in (124, 388, 653, 894):
        branch(x, 151, 3, 2, 19, 245)
        branch(x, 151, -4, 1, 16, 210)
        branch(x + 23, 163, 0, 3, 16, 215)
    halo = mask.filter(ImageFilter.GaussianBlur(7)).point(lambda v: min(255, v * 7))
    img = Image.new('RGBA', (W, H), (178, 123, 255, 0))
    img.putalpha(halo)
    img.paste((246, 231, 255, 255), mask=mask)
    img.save(OUT / 'storm_discharge.png')


if __name__ == '__main__':
    OUT.mkdir(parents=True, exist_ok=True)
    clouds()
    discharge()
