"""Generate the pixel-art layers for the Gear Heart interlude (Pillow)."""

from math import cos, hypot, sin, tau
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'mods/dimensionworks-transfer/src/main/resources/assets/dimensionworks_transfer/textures/gui/archive'
RNG = Random(200)
W, H = 512, 256


def skyline():
    sky = Image.new('RGB', (W, H))
    d = ImageDraw.Draw(sky)
    stops = [(0, (12, 18, 44)), (74, (69, 57, 103)), (112, (190, 90, 113)),
             (154, (255, 178, 102)), (198, (242, 102, 73)), (H, (63, 28, 54))]
    for (a, c), (b, e) in zip(stops, stops[1:]):
        for y in range(a, b):
            t = ((y - a) // 3 * 3) / (b - a)
            d.line((0, y, W, y), tuple(round(i + (j - i) * t) for i, j in zip(c, e)))
    for _ in range(140):
        d.point((RNG.randrange(W), RNG.randrange(92)), RNG.choice(['#efdbcb', '#9377a4']))
    d.ellipse((227, 103, 285, 161), '#ffe4a8')
    for _ in range(56):
        x, y = RNG.randrange(W), RNG.randint(63, 158)
        col = sky.getpixel((0, y - RNG.randint(6, 16)))
        for i in range(RNG.randint(1, 5)):
            d.rectangle((x - RNG.randrange(40), y, x + RNG.randrange(40), y + 1), col)
            y -= 2
    for base, color, edge, light in [(171, '#a24e60', '#ef8a65', '#ffb475'),
                                     (194, '#573856', '#b75e60', '#fe985c'),
                                     (214, '#29233e', '#834452', '#eb734f')]:
        for x in range(-6, W, 14):
            top = base - RNG.randint(14, 54)
            width = RNG.randint(16, 42)
            d.rectangle((x, top, x + width, H), color)
            d.line((x, top, x + width, top), edge)
            for j in range(x + 3, x + width, 5):
                for k in range(top + 4, base, 6):
                    if RNG.random() < .42:
                        d.rectangle((j, k, j + 2, k + 1), RNG.choice([edge, light]))
            if abs(x - 256) > 43 and RNG.random() < .4:
                y = top - RNG.randint(18, 62)
                d.rectangle((x, y, x + 7, top), color)
                d.line((x + 6, y, x + 6, top), edge)
                for k in (y, y + 7, y + 9, top - 6):
                    d.rectangle((x - 1, k, x + 8, k + 1), color)
                d.point((x, y - 1), '#ff6942')
    sky.save(OUT / 'sky.png')


def works():
    img = Image.new('RGBA', (W, H))
    d = ImageDraw.Draw(img)
    dark, iron, lit = '#131527', '#373047', '#ae5551'
    for x, y, span in [(80, 39, 353), (116, 62, 273), (115, 73, 273)]:
        d.line([(x + i, y + round(sin(tau * i / span / 2) * 45)) for i in range(span + 1)], dark)
    for x in (63, 112, 382, 428):
        y = 16 if x in (63, 428) else 54
        d.rectangle((x, y, x + 18, H), dark)
        d.rectangle((x + 2, y, x + 6, H), iron)
        edge = x + 18 if x < 256 else x
        d.line((edge, y, edge, H), lit)
        for k in range(y, 189, 23):
            d.rectangle((x - 3, k, x + 21, k + 5), dark)
            d.line((x - 2, k, x + 20, k), lit)
            d.line((x - 2, k + 2, x + 20, k + 2), iron)
        for k in range(y + 8, 189, 5):
            d.line((x + 10, k, x + 15, k), iron)
        d.rectangle((x + 8, y - 3, x + 9, y - 2), '#ff7744')
    for x in (0, 350):
        for i in range(0, 162, 18):
            d.line((x + i, 135, x + i + 9, 149, x + i + 18, 135), dark, 3)
            d.line((x + i, 126, x + i, 136), dark)
        for y in (126, 130, 135, 136, 149, 150):
            d.line((x, y, x + 162, y), dark)
    d.rectangle((0, 171, W, H), dark)
    for y, color in [(171, '#ffaf69'), (173, lit), (176, iron), (190, lit), (192, iron)]:
        d.line((0, y, W, y), color, 2)
    for i in range(0, W, 16):
        d.ellipse((i, 178, i + 11, 189), iron, lit)
        d.ellipse((i + 4, 182, i + 7, 185), dark)
        d.polygon([(i, 194), (i + 8, 194), (i + 3, 201), (i - 5, 201)], iron)
    img.save(OUT / 'works.png')
    box = Image.new('RGBA', (64, 64))
    d = ImageDraw.Draw(box)
    d.polygon([(3, 14), (43, 10), (61, 18), (22, 23)], '#ffda91', dark)
    d.polygon([(3, 14), (22, 22), (22, 62), (3, 54)], '#83443a', dark)
    d.polygon([(22, 22), (61, 18), (61, 58), (22, 62)], '#ce7747', dark)
    d.line((4, 15, 22, 23, 60, 19), '#ffbe70', 2)
    d.line((22, 13, 40, 21, 40, 59), '#efb762', 6)
    d.line((13, 19, 13, 58), '#ae5e43', 4)
    d.rectangle((29, 30, 52, 46), '#ffe8af', '#9e4b37')
    for x in (32, 34, 35, 38, 41, 43, 44, 45, 47, 49):
        d.line((x, 39, x, 43), dark)
    d.line((32, 34, 39, 34), dark, 2)
    box.save(OUT / 'parcel.png')


def relay():
    img = Image.new('RGBA', (192, 192))
    d = ImageDraw.Draw(img)
    for r, color in [(85, '#100f21'), (83, '#ca824e'), (81, '#412e40'), (77, '#222439'),
                     (73, '#ffd585'), (72, '#381e33'), (69, '#111828'), (66, '#408994'), (65, '#10243900')]:
        d.ellipse((96 - r, 96 - r, 96 + r, 96 + r), color)
    for i in range(48):
        a = i * tau / 48

        def band(r, end, half, color):
            d.polygon([(round(96 + x * cos(a) - y * sin(a)), round(96 + x * sin(a) + y * cos(a)))
                       for x, y in [(r, -half), (end, -half), (end, half), (r, half)]], color)

        band(74, 80, 3, '#72504b')
        band(77, 80, 2, '#efa85c')
        band(61, 68, 1, '#58dfd8')
        if i % 4 == 0:
            band(60, 94, 9, '#121324')
            band(63, 91, 7, '#a76649')
            band(65, 89, 6, '#393043')
            band(71, 87, 4, '#247389')
            band(72, 86, 2, '#91ffec')
            band(61, 66, 6, '#ffd081')
    img.save(OUT / 'relay.png')
    heart = Image.open(ROOT / 'kubejs/assets/kubejs/textures/item/gear_heart_normal.png')
    heart.save(OUT / 'heart.png')


def spark():
    img = Image.new('RGBA', (96, 96))
    for x in range(96):
        for y in range(96):
            dx, dy = x - 47.5, y - 47.5
            r = hypot(dx, dy) / 48
            alpha = 1 if r < .39 else .76 * max(0, (1 - r) / .61) ** 2
            if abs(r - .49) < .018:
                alpha = .86
            img.putpixel((x, y), (255, 255, 255, round(255 * alpha)))
    img.save(OUT / 'spark.png')


if __name__ == '__main__':
    OUT.mkdir(parents=True, exist_ok=True)
    skyline()
    works()
    relay()
    spark()
