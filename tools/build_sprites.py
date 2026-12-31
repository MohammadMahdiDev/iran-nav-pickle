#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""ساخت اسپرایت‌شیت MapLibre (sprite.json + sprite.png + sprite@2x.png) برای آیکن‌های
دوربین سرعت، دست‌انداز و نقاط شاخص — کاملاً وکتوری با Pillow، آفلاین."""
import json
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "sprites")
os.makedirs(OUT, exist_ok=True)

AMBER = (242, 174, 82, 255)
CORAL = (224, 90, 90, 255)
DARK = (23, 21, 30, 255)
CREAM = (243, 237, 228, 255)
TEAL = (79, 176, 165, 255)
PLUM = (92, 74, 122, 255)

S = 4  # supersample
BASE = 48  # logical px


def hexc(rgb):
    return rgb


def badge(d, r, fill, ring=None, ringw=2):
    c = BASE * S // 2
    if ring:
        d.ellipse([c - r - ringw * S, c - r - ringw * S, c + r + ringw * S, c + r + ringw * S], fill=ring)
    d.ellipse([c - r, c - r, c + r, c + r], fill=fill)


def icon_camera(d):
    badge(d, 19 * S, DARK, ring=CORAL, ringw=2)
    # بدنه دوربین
    d.rounded_rectangle([12 * S, 17 * S, 36 * S, 32 * S], radius=3 * S, fill=CREAM)
    d.polygon([(36 * S, 21 * S), (41 * S, 18 * S), (41 * S, 31 * S), (36 * S, 28 * S)], fill=CREAM)
    d.ellipse([18 * S, 18 * S, 30 * S, 30 * S], fill=CORAL)
    d.ellipse([21 * S, 21 * S, 27 * S, 27 * S], fill=DARK)
    d.ellipse([23 * S, 21.5 * S, 25 * S, 23.5 * S], fill=CREAM)


def icon_hazard(d):
    badge(d, 19 * S, DARK, ring=AMBER, ringw=2)
    d.rounded_rectangle([12 * S, 27 * S, 36 * S, 32 * S], radius=2 * S, fill=AMBER)
    d.pieslice([14 * S, 16 * S, 34 * S, 34 * S], 180, 360, fill=AMBER)
    d.line([(10 * S, 32 * S), (38 * S, 32 * S)], fill=CREAM, width=2 * S)


def icon_manual_camera(d):
    badge(d, 21 * S, CORAL, ring=CREAM, ringw=2)
    d.rounded_rectangle([11 * S, 17 * S, 33 * S, 31 * S], radius=3 * S, fill=DARK)
    d.ellipse([17 * S, 19 * S, 29 * S, 31 * S], fill=CREAM)
    d.ellipse([20.5 * S, 22.5 * S, 25.5 * S, 27.5 * S], fill=DARK)


def icon_manual_hazard(d):
    badge(d, 21 * S, AMBER, ring=CREAM, ringw=2)
    d.polygon([(24 * S, 11 * S), (37 * S, 34 * S), (11 * S, 34 * S)], fill=DARK)
    d.line([(24 * S, 20 * S), (24 * S, 27 * S)], fill=AMBER, width=3 * S)
    d.ellipse([22 * S, 28.5 * S, 26 * S, 32.5 * S], fill=AMBER)


def poi(fn, bg=PLUM, fg=CREAM):
    def draw(d):
        badge(d, 17 * S, DARK, ring=bg, ringw=2)
        fn(d)
    return draw


def _cross(d, fg, w=4):
    d.rounded_rectangle([21 * S, 13 * S, 27 * S, 35 * S], radius=1 * S, fill=fg)
    d.rounded_rectangle([13 * S, 21 * S, 35 * S, 27 * S], radius=1 * S, fill=fg)


def _rect(d, fg):
    d.rounded_rectangle([15 * S, 14 * S, 33 * S, 34 * S], radius=2 * S, fill=fg)


def icon_fuel(d):
    d.rounded_rectangle([15 * S, 13 * S, 28 * S, 35 * S], radius=2 * S, fill=CREAM)
    d.rectangle([19 * S, 17 * S, 25 * S, 22 * S], fill=PLUM)
    d.line([(28 * S, 22 * S), (34 * S, 22 * S), (34 * S, 32 * S)], fill=CREAM, width=2 * S)


def icon_mosque(d):
    d.pieslice([14 * S, 17 * S, 34 * S, 37 * S], 180, 360, fill=CREAM)
    d.rectangle([14 * S, 27 * S, 34 * S, 35 * S], fill=CREAM)
    d.line([(24 * S, 11 * S), (24 * S, 19 * S)], fill=CREAM, width=2 * S)
    d.rectangle([16 * S, 32 * S, 32 * S, 35 * S], fill=PLUM)


def icon_restaurant(d):
    d.line([(17 * S, 12 * S), (17 * S, 36 * S)], fill=CREAM, width=3 * S)
    d.line([(13 * S, 13 * S), (13 * S, 20 * S)], fill=CREAM, width=2 * S)
    d.line([(21 * S, 13 * S), (21 * S, 20 * S)], fill=CREAM, width=2 * S)
    d.line([(13 * S, 20 * S), (21 * S, 20 * S)], fill=CREAM, width=2 * S)
    d.line([(31 * S, 12 * S), (31 * S, 36 * S)], fill=CREAM, width=3 * S)
    d.pieslice([26 * S, 11 * S, 33 * S, 24 * S], 0, 180, fill=CREAM)


def icon_cafe(d):
    d.rounded_rectangle([14 * S, 19 * S, 30 * S, 34 * S], radius=3 * S, fill=CREAM)
    d.arc([24 * S, 21 * S, 35 * S, 31 * S], -90, 90, fill=CREAM, width=2 * S)
    d.line([(13 * S, 36 * S), (33 * S, 36 * S)], fill=CREAM, width=2 * S)
    d.line([(19 * S, 13 * S), (19 * S, 16 * S)], fill=CREAM, width=2 * S)
    d.line([(25 * S, 13 * S), (25 * S, 16 * S)], fill=CREAM, width=2 * S)


def icon_school(d):
    d.polygon([(12 * S, 19 * S), (24 * S, 13 * S), (36 * S, 19 * S), (24 * S, 25 * S)], fill=CREAM)
    d.line([(24 * S, 24 * S), (24 * S, 35 * S)], fill=CREAM, width=2 * S)
    d.line([(16 * S, 22 * S), (16 * S, 31 * S)], fill=CREAM, width=2 * S)
    d.line([(32 * S, 22 * S), (32 * S, 31 * S)], fill=CREAM, width=2 * S)
    d.line([(16 * S, 31 * S), (24 * S, 35 * S), (32 * S, 31 * S)], fill=CREAM, width=2 * S)


def icon_university(d):
    d.pieslice([17 * S, 12 * S, 31 * S, 26 * S], 180, 360, fill=CREAM)
    for x in (16, 22, 28, 34):
        d.line([(x * S, 20 * S), (x * S, 32 * S)], fill=CREAM, width=2 * S)
    d.line([(12 * S, 34 * S), (36 * S, 34 * S)], fill=CREAM, width=3 * S)


def icon_bank(d):
    d.polygon([(12 * S, 19 * S), (24 * S, 12 * S), (36 * S, 19 * S)], fill=CREAM)
    for x in (16, 24, 32):
        d.line([(x * S, 21 * S), (x * S, 31 * S)], fill=CREAM, width=3 * S)
    d.line([(12 * S, 34 * S), (36 * S, 34 * S)], fill=CREAM, width=3 * S)


def icon_supermarket(d):
    d.line([(12 * S, 15 * S), (16 * S, 15 * S), (20 * S, 30 * S), (33 * S, 30 * S), (36 * S, 19 * S), (17 * S, 19 * S)], fill=CREAM, width=2 * S)
    d.ellipse([20 * S, 32 * S, 24 * S, 36 * S], fill=CREAM)
    d.ellipse([29 * S, 32 * S, 33 * S, 36 * S], fill=CREAM)


def icon_shop(d):
    d.rounded_rectangle([14 * S, 18 * S, 34 * S, 35 * S], radius=2 * S, fill=CREAM)
    d.arc([18 * S, 11 * S, 30 * S, 25 * S], 180, 360, fill=CREAM, width=2 * S)


def icon_metro(d):
    d.rounded_rectangle([14 * S, 12 * S, 34 * S, 32 * S], radius=4 * S, fill=CREAM)
    d.rectangle([17 * S, 16 * S, 31 * S, 23 * S], fill=PLUM)
    d.ellipse([17 * S, 26 * S, 21 * S, 30 * S], fill=PLUM)
    d.ellipse([27 * S, 26 * S, 31 * S, 30 * S], fill=PLUM)
    d.line([(16 * S, 35 * S), (20 * S, 32 * S)], fill=CREAM, width=2 * S)
    d.line([(32 * S, 35 * S), (28 * S, 32 * S)], fill=CREAM, width=2 * S)


def icon_bus(d):
    d.rounded_rectangle([12 * S, 15 * S, 36 * S, 32 * S], radius=3 * S, fill=CREAM)
    d.rectangle([15 * S, 18 * S, 33 * S, 24 * S], fill=PLUM)
    d.ellipse([15 * S, 31 * S, 20 * S, 36 * S], fill=CREAM)
    d.ellipse([28 * S, 31 * S, 33 * S, 36 * S], fill=CREAM)


def icon_park(d):
    d.ellipse([15 * S, 11 * S, 33 * S, 29 * S], fill=CREAM)
    d.polygon([(24 * S, 22 * S), (17 * S, 33 * S), (31 * S, 33 * S)], fill=CREAM)
    d.rectangle([22 * S, 31 * S, 26 * S, 37 * S], fill=CREAM)


def icon_hotel(d):
    d.rectangle([13 * S, 18 * S, 35 * S, 23 * S], fill=CREAM)
    d.rectangle([13 * S, 23 * S, 26 * S, 29 * S], fill=CREAM)
    d.rectangle([27 * S, 20 * S, 35 * S, 29 * S], fill=CREAM)
    d.line([(13 * S, 29 * S), (13 * S, 34 * S)], fill=CREAM, width=2 * S)
    d.line([(35 * S, 29 * S), (35 * S, 34 * S)], fill=CREAM, width=2 * S)
    d.ellipse([15 * S, 14 * S, 21 * S, 20 * S], fill=CREAM)


def icon_star(d):
    import math
    pts = []
    for i in range(10):
        r = 12 * S if i % 2 == 0 else 5 * S
        a = -math.pi / 2 + i * math.pi / 5
        pts.append((24 * S + r * math.cos(a), 24 * S + r * math.sin(a)))
    d.polygon(pts, fill=CREAM)


def icon_museum(d):
    d.polygon([(12 * S, 18 * S), (24 * S, 11 * S), (36 * S, 18 * S)], fill=CREAM)
    for x in (15, 21, 27, 33):
        d.line([(x * S, 20 * S), (x * S, 32 * S)], fill=CREAM, width=2 * S)
    d.line([(12 * S, 34 * S), (36 * S, 34 * S)], fill=CREAM, width=3 * S)


def icon_dot(d):
    d.ellipse([18 * S, 18 * S, 30 * S, 30 * S], fill=CREAM)


def icon_sport(d):
    d.ellipse([14 * S, 14 * S, 34 * S, 34 * S], outline=CREAM, width=2 * S)
    d.line([(14 * S, 24 * S), (34 * S, 24 * S)], fill=CREAM, width=2 * S)
    d.line([(24 * S, 14 * S), (24 * S, 34 * S)], fill=CREAM, width=2 * S)


def icon_taxi(d):
    d.rounded_rectangle([12 * S, 20 * S, 36 * S, 31 * S], radius=3 * S, fill=CREAM)
    d.polygon([(16 * S, 20 * S), (19 * S, 14 * S), (29 * S, 14 * S), (32 * S, 20 * S)], fill=CREAM)
    d.rectangle([21 * S, 11 * S, 27 * S, 14 * S], fill=CREAM)
    d.ellipse([15 * S, 29 * S, 20 * S, 34 * S], fill=CREAM)
    d.ellipse([28 * S, 29 * S, 33 * S, 34 * S], fill=CREAM)


def icon_pharmacy(d):
    _cross(d, CREAM, 4)


def icon_police(d):
    d.polygon([(24 * S, 12 * S), (35 * S, 16 * S), (34 * S, 28 * S), (24 * S, 36 * S), (14 * S, 28 * S), (13 * S, 16 * S)], fill=CREAM)


ICONS = [
    ("speed_camera", icon_camera),
    ("hazard", icon_hazard),
    ("manual_camera", icon_manual_camera),
    ("manual_hazard", icon_manual_hazard),
    ("poi_fuel", poi(icon_fuel, AMBER)),
    ("poi_hospital", poi(icon_pharmacy, CORAL)),
    ("poi_pharmacy", poi(icon_pharmacy, TEAL)),
    ("poi_mosque", poi(icon_mosque, TEAL)),
    ("poi_restaurant", poi(icon_restaurant, CORAL)),
    ("poi_cafe", poi(icon_cafe, PLUM)),
    ("poi_school", poi(icon_school, PLUM)),
    ("poi_university", poi(icon_university, PLUM)),
    ("poi_bank", poi(icon_bank, AMBER)),
    ("poi_supermarket", poi(icon_supermarket, AMBER)),
    ("poi_shop", poi(icon_shop, PLUM)),
    ("poi_metro", poi(icon_metro, TEAL)),
    ("poi_bus", poi(icon_bus, TEAL)),
    ("poi_park", poi(icon_park, TEAL)),
    ("poi_hotel", poi(icon_hotel, PLUM)),
    ("poi_attraction", poi(icon_star, AMBER)),
    ("poi_museum", poi(icon_museum, AMBER)),
    ("poi_sport", poi(icon_sport, TEAL)),
    ("poi_taxi", poi(icon_taxi, AMBER)),
    ("poi_police", poi(icon_police, TEAL)),
    ("poi_default", poi(icon_dot, PLUM)),
]


def render(scale):
    size = BASE * scale
    cols = 5
    rows = (len(ICONS) + cols - 1) // cols
    atlas = Image.new("RGBA", (cols * size, rows * size), (0, 0, 0, 0))
    meta = {}
    for i, (name, fn) in enumerate(ICONS):
        cx = (i % cols) * size
        cy = (i // cols) * size
        img = Image.new("RGBA", (BASE * S, BASE * S), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        fn(d)
        img = img.resize((size, size), Image.LANCZOS)
        atlas.alpha_composite(img, (cx, cy))
        meta[name] = {"x": cx, "y": cy, "width": size, "height": size, "pixelRatio": scale}
    return atlas, meta


for scale, suffix in ((1, ""), (2, "@2x")):
    atlas, meta = render(scale)
    atlas.save(os.path.join(OUT, f"sprite{suffix}.png"))
    with open(os.path.join(OUT, f"sprite{suffix}.json"), "w", encoding="utf-8") as f:
        json.dump(meta, f, ensure_ascii=False, indent=0)
print("sprites:", len(ICONS), "→", OUT)
