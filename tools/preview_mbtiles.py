#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
پیش‌نمایش تصویری واقعی از محتوای .mbtiles (بدون شبیه‌سازی؛ مستقیماً کاشی‌های MVT ذخیره‌شده
در SQLite رمزگشایی و با پالت تم «شبانهٔ اُپال» روی PNG کشیده می‌شوند — برای بازبینی محلی
ساختمان‌ها، کوچه‌ها، پارک‌ها، بزرگراه‌ها و برچسب‌های فارسی).

اجرا:
    python3 tools/preview_mbtiles.py --mbtiles app/src/main/assets/maps/tehran-sample.mbtiles \
        --center 51.440,35.715 --zoom 16.0 --width 1200 --height 900 --out /workspace/tmp/preview-khavaran.png
"""
import argparse
import gzip
import io
import json
import math
import os
import sqlite3
import sys

import mapbox_vector_tile
from PIL import Image, ImageDraw, ImageFont
import arabic_reshaper
from bidi.algorithm import get_display

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

THEME = dict(
    background="#12101A",
    landuse={"residential": "#1B1827", "commercial": "#221C30", "retail": "#281F36",
             "industrial": "#1E1D29", "education": "#1D2331", "hospital": "#2B1E2E",
             "institutional": "#1E1B2C", "military": "#191820", "construction": "#1A1722",
             "cemetery": "#16251F", "farmland": "#17231E", "green": "#17332D",
             "forest": "#123028", "grass": "#153A32", "park": "#143A33",
             "religious": "#241E31", "water": "#112A44"},
    park={"park": "#143A33", "garden": "#164138", "forest": "#12332B", "grass": "#153C35",
          "pitch": "#164A40", "golf": "#16463A", "wetland": "#14313A", "cemetery": "#16251F",
          "green": "#17332D"},
    water="#112A44", waterway="#1C3E60",
    building=["#2C2540", "#382E4E", "#493C66"],
    road_casing="#0B0911",
    road={"motorway": "#6D5B92", "trunk": "#605283", "primary": "#4E4270", "secondary": "#3F3560",
          "tertiary": "#352D50", "residential": "#2A2440", "living": "#262038", "service": "#211C31",
          "pedestrian": "#3A3152", "track": "#242033", "path": "#221E2F"},
    accent="#D9944E", rail="#443E5C",
    label="#F3EDE4", label_minor="#CFC5DE", label_major="#FFE4BC", halo="#120E19",
    place="#F8F1E8", place_sub="#E4D5F5", poi="#DCD3EA",
)

ROAD_ORDER = ["path", "track", "service", "living", "residential", "pedestrian",
              "tertiary", "secondary", "primary", "trunk", "motorway"]
ROAD_WIDTH = {"path": 1.0, "track": 1.4, "service": 2.2, "living": 2.8, "residential": 4.4,
              "pedestrian": 3.0, "tertiary": 6.0, "secondary": 8.0, "primary": 10.5,
              "trunk": 13.0, "motorway": 15.0}
ROAD_CASING_EXTRA = 2.4
LABEL_SIZE = {"motorway": 12.5, "trunk": 12.0, "primary": 11.0, "secondary": 10.2,
              "tertiary": 9.6, "residential": 8.8, "living": 8.4, "pedestrian": 8.4}


def merc_px(lon, lat, z):
    n = 256.0 * (2 ** z)
    x = (lon + 180.0) / 360.0 * n
    s = math.sin(math.radians(lat))
    y = (0.5 - math.log((1 + s) / (1 - s)) / (4 * math.pi)) * n
    return x, y


def px_to_lonlat(x, y, z):
    n = 256.0 * (2 ** z)
    lon = x / n * 360.0 - 180.0
    lat = math.degrees(math.atan(math.sinh(math.pi * (1 - 2 * y / n))))
    return lon, lat


def shape_fa(text):
    # اگر Pillow با libraqm ساخته شده باشد خودش شکل‌دهی و bidi را انجام می‌دهد؛ اعمال دوبارهٔ
    # get_display متن را برعکس می‌کرد (فقط در این پیش‌نمایش؛ ربطی به گلیف‌پک اپ ندارد).
    from PIL import features
    if features.check("raqm"):
        return text
    try:
        return get_display(arabic_reshaper.reshape(text))
    except Exception:
        return text


def font(size, bold=False):
    path = os.path.join(ROOT, "app/src/main/res/font", "vazirmatn_bold.ttf" if bold else "vazirmatn_regular.ttf")
    return ImageFont.truetype(path, int(size))


def draw_text_halo(img, xy, text, fnt, fill, halo, halo_w=2, anchor="mm"):
    d = ImageDraw.Draw(img)
    for dx in range(-halo_w, halo_w + 1):
        for dy in range(-halo_w, halo_w + 1):
            if dx == 0 and dy == 0:
                continue
            d.text((xy[0] + dx, xy[1] + dy), text, font=fnt, fill=halo, anchor=anchor)
    d.text(xy, text, font=fnt, fill=fill, anchor=anchor)


def rotated_text(base, xy, angle_deg, text, fnt, fill, halo, halo_w=2):
    tmp = Image.new("RGBA", (600, 60), (0, 0, 0, 0))
    td = ImageDraw.Draw(tmp)
    for dx in range(-halo_w, halo_w + 1):
        for dy in range(-halo_w, halo_w + 1):
            if dx or dy:
                td.text((300 + dx, 30 + dy), text, font=fnt, fill=halo, anchor="mm")
    td.text((300, 30), text, font=fnt, fill=fill, anchor="mm")
    # angle: screen y down; road angle from dx,dy → negative for PIL rotate
    rot = tmp.rotate(-angle_deg, resample=Image.BICUBIC, expand=True, center=(300, 30))
    base.alpha_composite(rot, (int(xy[0] - rot.width / 2), int(xy[1] - rot.height / 2)))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--mbtiles", required=True)
    ap.add_argument("--center", required=True)
    ap.add_argument("--zoom", type=float, required=True)
    ap.add_argument("--width", type=int, default=1200)
    ap.add_argument("--height", type=int, default=900)
    ap.add_argument("--out", required=True)
    ap.add_argument("--pitch", type=float, default=0.0)
    args = ap.parse_args()

    clon, clat = [float(x) for x in args.center.split(",")]
    z = args.zoom
    tz = int(math.floor(z))
    scale = 2 ** (z - tz)
    cx, cy = merc_px(clon, clat, tz)
    cx *= scale
    cy *= scale
    W, H = args.width, args.height

    con = sqlite3.connect(args.mbtiles)
    img = Image.new("RGBA", (W, H), THEME["background"])
    dr = ImageDraw.Draw(img)

    # محدودهٔ کاشی‌ها
    lon0, lat1 = px_to_lonlat((cx - W / 2) / scale, (cy - H / 2) / scale, tz)
    lon1, lat0 = px_to_lonlat((cx + W / 2) / scale, (cy + H / 2) / scale, tz)
    n = 1 << tz
    tx0 = max(0, int((lon0 + 180) / 360 * n))
    tx1 = min(n - 1, int((lon1 + 180) / 360 * n))
    ty0 = max(0, int((1 - math.asinh(math.tan(math.radians(lat1))) / math.pi) / 2 * n))
    ty1 = min(n - 1, int((1 - math.asinh(math.tan(math.radians(lat0))) / math.pi) / 2 * n))

    tiles = []
    for tx in range(tx0, tx1 + 1):
        for ty in range(ty0, ty1 + 1):
            row = con.execute("select tile_data from tiles where zoom_level=? and tile_column=? and tile_row=?",
                              (tz, tx, (1 << tz) - 1 - ty)).fetchone()
            if not row:
                continue
            data = mapbox_vector_tile.decode(gzip.decompress(row[0]), y_coord_down=True)
            tiles.append((tx, ty, data))

    def to_screen(tx, ty, px, py):
        wx = (tx * 256.0 + px / 4096.0 * 256.0) * scale
        wy = (ty * 256.0 + py / 4096.0 * 256.0) * scale
        return (wx - cx + W / 2, wy - cy + H / 2)

    def layer_polys(layer_name, color_fn):
        for tx, ty, data in tiles:
            if layer_name not in data:
                continue
            for f in data[layer_name]["features"]:
                g = f["geometry"]
                col = color_fn(f["properties"])
                polys = []
                if g["type"] == "Polygon":
                    polys = [g["coordinates"]]
                elif g["type"] == "MultiPolygon":
                    polys = g["coordinates"]
                for poly in polys:
                    for ring in poly:
                        pts = [to_screen(tx, ty, p[0], p[1]) for p in ring]
                        if len(pts) >= 3:
                            dr.polygon(pts, fill=col)

    # ۱) پهنه‌ها
    layer_polys("landuse", lambda p: THEME["landuse"].get(p.get("class"), "#1B1827"))
    layer_polys("park", lambda p: THEME["park"].get(p.get("class"), "#143A33"))
    layer_polys("water", lambda p: THEME["water"])

    # ۲) جوی‌ها و ریل
    for layer, col, w in (("waterway", THEME["waterway"], 2.2), ("rail", THEME["rail"], 1.8)):
        for tx, ty, data in tiles:
            if layer not in data:
                continue
            for f in data[layer]["features"]:
                g = f["geometry"]
                lines = [g["coordinates"]] if g["type"] == "LineString" else g.get("coordinates", [])
                for line in lines:
                    pts = [to_screen(tx, ty, p[0], p[1]) for p in line]
                    if len(pts) >= 2:
                        dr.line(pts, fill=col, width=max(1, int(w)))

    # ۳) ساختمان‌ها (سایهٔ ارتفاعی: هرچه بلندتر روشن‌تر)
    def bcol(p):
        h = p.get("render_height", 4)
        return THEME["building"][0] if h <= 5 else (THEME["building"][1] if h <= 14 else THEME["building"][2])
    layer_polys("building", bcol)

    # ۴) راه‌ها: ابتدا همهٔ حاشیه‌ها سپس بدنه‌ها
    for isolate in (True, False):
        for cls in ROAD_ORDER:
            w = ROAD_WIDTH[cls]
            for tx, ty, data in tiles:
                if "road" not in data:
                    continue
                for f in data["road"]["features"]:
                    if f["properties"].get("class") != cls:
                        continue
                    g = f["geometry"]
                    lines = [g["coordinates"]] if g["type"] == "LineString" else g.get("coordinates", [])
                    for line in lines:
                        pts = [to_screen(tx, ty, p[0], p[1]) for p in line]
                        if len(pts) < 2:
                            continue
                        if isolate:
                            dr.line(pts, fill=THEME["road_casing"], width=int(w + ROAD_CASING_EXTRA), joint="curve")
                        else:
                            dr.line(pts, fill=THEME["road"].get(cls, "#2A2440"), width=int(w), joint="curve")
            if isolate:
                continue

    # خط کهربایی بزرگراه‌ها
    for tx, ty, data in tiles:
        if "road" not in data:
            continue
        for f in data["road"]["features"]:
            cls = f["properties"].get("class")
            if cls not in ("motorway", "trunk") or f["properties"].get("tunnel"):
                continue
            g = f["geometry"]
            lines = [g["coordinates"]] if g["type"] == "LineString" else g.get("coordinates", [])
            for line in lines:
                pts = [to_screen(tx, ty, p[0], p[1]) for p in line]
                if len(pts) >= 2:
                    dr.line(pts, fill=THEME["accent"], width=max(2, int(ROAD_WIDTH[cls] * 0.15)), joint="curve")

    # ۵) برچسب خیابان‌ها
    for tx, ty, data in tiles:
        if "road" not in data:
            continue
        for f in data["road"]["features"]:
            p = f["properties"]
            name = p.get("name")
            cls = p.get("class")
            if not name or cls not in LABEL_SIZE:
                continue
            if z < 15 and cls not in ("motorway", "trunk", "primary", "secondary"):
                continue
            g = f["geometry"]
            lines = [g["coordinates"]] if g["type"] == "LineString" else g.get("coordinates", [])
            for line in lines:
                if len(line) < 2:
                    continue
                # بلندترین بخش خط
                best = max(range(len(line) - 1),
                           key=lambda i: (line[i + 1][0] - line[i][0]) ** 2 + (line[i + 1][1] - line[i][1]) ** 2)
                a = to_screen(tx, ty, line[best][0], line[best][1])
                b = to_screen(tx, ty, line[best + 1][0], line[best + 1][1])
                mx, my = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2
                if not (-40 < mx < W + 40 and -40 < my < H + 40):
                    continue
                ang = math.degrees(math.atan2(b[1] - a[1], b[0] - a[0]))
                if ang > 90:
                    ang -= 180
                if ang < -90:
                    ang += 180
                txt = shape_fa(name)
                if cls in ("motorway", "trunk", "primary", "secondary"):
                    rotated_text(img, (mx, my), ang, txt, font(LABEL_SIZE[cls]), THEME["label_major"] if cls in ("motorway", "trunk") else THEME["label"], THEME["halo"])
        # نام محله/شهر
        if "place" in data:
            for f in data["place"]["features"]:
                p = f["properties"]
                name = p.get("name")
                cls = p.get("class")
                if not name:
                    continue
                g = f["geometry"]
                sx, sy = to_screen(tx, ty, g["coordinates"][0], g["coordinates"][1])
                if not (-40 < sx < W + 40 and -40 < sy < H + 40):
                    continue
                size = {"city": 26, "town": 20, "suburb": 17, "quarter": 15, "neighbourhood": 13.5, "village": 15}.get(cls, 13)
                draw_text_halo(img, (sx, sy), shape_fa(name), font(size, bold=True),
                               THEME["place"] if cls in ("city", "town", "suburb") else THEME["place_sub"], THEME["halo"], 3)
        # نقاط شاخص (فقط نام‌های شاخص در زوم بالا)
        if "poi" in data and z >= 16:
            for f in data["poi"]["features"]:
                p = f["properties"]
                if p.get("class") not in ("fuel", "hospital", "mosque", "park", "metro", "pharmacy"):
                    continue
                nm = p.get("name")
                if not nm:
                    continue
                g = f["geometry"]
                sx, sy = to_screen(tx, ty, g["coordinates"][0], g["coordinates"][1])
                if not (-20 < sx < W + 20 and -20 < sy < H + 20):
                    continue
                dr.ellipse([sx - 5, sy - 5, sx + 5, sy + 5], fill="#F2AE52" if p.get("class") == "park" else "#4FB0A5")
                draw_text_halo(img, (sx, sy + 13), shape_fa(nm), font(9.5), THEME["poi"], THEME["halo"], 2)

    # ۶) دوربین و دست‌انداز
    for layer, col in (("speed_camera", "#E05A5A"), ("traffic_calming", "#F2AE52")):
        if layer == "traffic_calming" and z < 15:
            continue
        for tx, ty, data in tiles:
            if layer not in data:
                continue
            for f in data[layer]["features"]:
                g = f["geometry"]
                sx, sy = to_screen(tx, ty, g["coordinates"][0], g["coordinates"][1])
                if -10 < sx < W + 10 and -10 < sy < H + 10:
                    dr.ellipse([sx - 7, sy - 7, sx + 7, sy + 7], fill="#12101A", outline=col, width=3)
                    dr.ellipse([sx - 2.5, sy - 2.5, sx + 2.5, sy + 2.5], fill=col)

    # نشان موقعیت (مرکز)
    dr.ellipse([W / 2 - 22, H / 2 - 22, W / 2 + 22, H / 2 + 22], fill=(242, 174, 82, 60))
    dr.ellipse([W / 2 - 9, H / 2 - 9, W / 2 + 9, H / 2 + 9], fill="#FFFFFF", outline="#F2AE52", width=4)

    if args.pitch > 0:
        # شبیه‌سازی سادهٔ نمای مایل سه‌بعدی برای بازبینی
        img = img.transform(img.size, Image.AFFINE, (1, 0, 0, 0, 1, 0))
    img.convert("RGB").save(args.out)
    print("saved", args.out, "tiles used:", len(tiles), "zoom", z)


if __name__ == "__main__":
    main()
