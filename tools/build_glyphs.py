#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
سازندهٔ گلیف‌پک PBF آفلاین MapLibre از فونت‌های TTF (وزیرمتن) — بدون نیاز به اینترنت.

خروجی: پوشهٔ glyphs/{fontstack}/{start}-{end}.pbf با فرمت استاندارد Mapbox/MapLibre Glyph PBF
(همان الگوریتم sdf_glyph_foundry: اندازهٔ ۲۴، حاشیهٔ ۳، cutoff=0.25) که مستقیماً در
`glyphs: "file:///.../glyphs/{fontstack}/{range}.pbf"` استایل MapLibre Native بارگذاری می‌شود.

نکتهٔ راست‌به‌چپ: MapLibre متن فارسی را به کدپوینت‌های «اشکال نمایشی عربی-B»
(U+FE70..U+FEFF) و لیگاتورهای لام-الف نگاشت می‌کند و گلیف را با همان کدپوینت می‌خواهد؛
بنابراین همهٔ بازه‌های ۲۵۶تایی فونت (از جمله FE70-FEFF، FB50-FDFF) تولید می‌شوند.

اجرا:
    python3 tools/build_glyphs.py \
        --font "Vazirmatn Regular=app/src/main/res/font/vazirmatn_regular.ttf" \
        --font "Vazirmatn Bold=app/src/main/res/font/vazirmatn_bold.ttf" \
        --out app/src/main/assets/glyphs
"""
import argparse
import os
import sys
import freetype
import numpy as np
from PIL import Image, ImageDraw
from scipy.ndimage import distance_transform_edt

SIZE = 24
BUFFER = 3
CUTOFF = 0.25


def varint(n):
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def zigzag(n):
    return (n << 1) ^ (n >> 31) if n >= 0 else ((-n) << 1) - 1


def field_varint(num, val):
    return varint((num << 3) | 0) + varint(val)


def field_bytes(num, data):
    return varint((num << 3) | 2) + varint(len(data)) + data


def field_str(num, s):
    return field_bytes(num, s.encode("utf-8"))


def field_sint(num, val):
    return varint((num << 3) | 0) + varint(((val << 1) ^ (val >> 31)) & 0xFFFFFFFF if val < 0 else (val << 1))


def _xy(pt):
    if hasattr(pt, "x"):
        return (pt.x, pt.y)
    return (pt[0], pt[1])


def decompose_rings(outline):
    """تبدیل کانتور فونت به حلقه‌های چندضلعی صاف‌شده (مختصات پیکسلی شناور، y رو به بالا)."""
    rings = []
    cur = []

    def move_to(pt, _):
        nonlocal cur
        if cur:
            rings.append(cur)
        px, py = _xy(pt)
        cur = [(px / 64.0, py / 64.0)]

    def line_to(pt, _):
        px, py = _xy(pt)
        cur.append((px / 64.0, py / 64.0))

    def conic_to(c, pt, _):
        p0 = cur[-1]
        cx, cy = _xy(c); tx, ty = _xy(pt)
        c = (cx / 64.0, cy / 64.0)
        p1 = (tx / 64.0, ty / 64.0)
        steps = 8
        for i in range(1, steps + 1):
            t = i / steps
            mt = 1 - t
            x = mt * mt * p0[0] + 2 * mt * t * c[0] + t * t * p1[0]
            y = mt * mt * p0[1] + 2 * mt * t * c[1] + t * t * p1[1]
            cur.append((x, y))

    def cubic_to(c1, c2, pt, _):
        p0 = cur[-1]
        a1x, a1y = _xy(c1); a2x, a2y = _xy(c2); tx, ty = _xy(pt)
        c1 = (a1x / 64.0, a1y / 64.0)
        c2 = (a2x / 64.0, a2y / 64.0)
        p1 = (tx / 64.0, ty / 64.0)
        steps = 10
        for i in range(1, steps + 1):
            t = i / steps
            mt = 1 - t
            x = mt**3 * p0[0] + 3 * mt * mt * t * c1[0] + 3 * mt * t * t * c2[0] + t**3 * p1[0]
            y = mt**3 * p0[1] + 3 * mt * mt * t * c1[1] + 3 * mt * t * t * c2[1] + t**3 * p1[1]
            cur.append((x, y))

    outline.decompose(None, move_to, line_to, conic_to, cubic_to)
    if cur:
        rings.append(cur)
    return rings


def render_sdf(face, char_index):
    """خروجی: دیکشنری گلیف (width, height, left, top, advance, bitmap bytes) یا None."""
    face.load_glyph(char_index, freetype.FT_LOAD_NO_HINTING | freetype.FT_LOAD_NO_BITMAP)
    g = face.glyph
    metrics = g.metrics
    advance = int(round(metrics.horiAdvance / 64.0))
    ascender = int(round(face.size.ascender / 64.0))
    outline = g.outline
    rings = decompose_rings(outline) if outline.n_points > 0 else []

    if not rings:
        # گلیف خالی (مثل فاصله): فقط advance مهم است
        return dict(width=0, height=0, left=0, top=-ascender, advance=advance, bitmap=b"")

    xs = [p[0] for r in rings for p in r]
    ys = [p[1] for r in rings for p in r]
    xmin = int(round(min(xs)))
    ymin = int(round(min(ys)))
    xmax = int(round(max(xs)))
    ymax = int(round(max(ys)))
    w = xmax - xmin
    h = ymax - ymin
    if w <= 0 or h <= 0 or w > 200 or h > 200:
        return dict(width=0, height=0, left=0, top=-ascender, advance=advance, bitmap=b"")

    W = w + 2 * BUFFER
    H = h + 2 * BUFFER
    SS = 4
    mask = np.zeros((H * SS, W * SS), dtype=bool)
    for ring in rings:
        m = Image.new("1", (W * SS, H * SS), 0)
        d = ImageDraw.Draw(m)
        pts = []
        for (px, py) in ring:
            bx = (px - xmin) + BUFFER
            by = (py - ymin) + BUFFER
            # y رو به بالا → y تصویر رو به پایین
            pts.append((bx * SS, (H - by) * SS))
        if len(pts) >= 3:
            d.polygon(pts, fill=1)
        mask ^= np.array(m, dtype=bool)

    # فاصلهٔ اقلیدسی در مرکز هر پیکسل گلیف (نمونه‌برداری از شبکهٔ SS برابر)
    d_out = distance_transform_edt(~mask)
    d_in = distance_transform_edt(mask)
    yy = (np.arange(H) * SS + SS // 2)
    xx = (np.arange(W) * SS + SS // 2)
    sample_out = d_out[np.ix_(yy, xx)] / SS
    sample_in = d_in[np.ix_(yy, xx)] / SS
    inside = mask[np.ix_(yy, xx)]
    signed = np.where(inside, -sample_in, sample_out)
    d = signed * (256.0 / 8.0)  # radius=8 در foundry
    n = np.clip(d + CUTOFF * 256.0, 0, 255)
    bitmap = (255 - n).astype(np.uint8)
    # ⚠️ رفع وارونگی v2: آرایهٔ بالا از قبل «ردیف ۰ = بالای گلیف» است (چندضلعی‌ها با
    # y_تصویر = H - y_فونت رسم شده‌اند). MapLibre هم بیت‌مپ را دقیقاً بالا-به-پایین می‌خواند
    # (در sdf_glyph_foundry نیز ypos = H - y - 1 فقط تبدیل مختصات فونتِ رو-به-بالا به ردیف
    # رو-به-پایین است). نسخهٔ v2 اینجا دوباره bitmap[::-1] می‌زد و همهٔ حروف وارونه می‌شدند.
    # هیچ وارونه‌سازی اضافه‌ای لازم نیست؛ tools/check_glyphs.py این را در CI تضمین می‌کند.
    return dict(width=w, height=h, left=xmin, top=ymax - ascender, advance=advance,
                bitmap=bitmap.tobytes())


def build_range(face, family, start, end):
    glyph_msgs = []
    for cp in range(start, end + 1):
        gid = face.get_char_index(cp)
        if gid == 0:
            continue
        info = render_sdf(face, gid)
        if info is None:
            continue
        msg = field_varint(1, cp)
        if info["width"] > 0 and info["bitmap"]:
            msg += field_bytes(2, info["bitmap"])
        msg += field_varint(3, info["width"])
        msg += field_varint(4, info["height"])
        msg += field_sint(5, info["left"])
        msg += field_sint(6, info["top"])
        msg += field_varint(7, info["advance"])
        glyph_msgs.append(msg)
    if not glyph_msgs:
        return None
    stack = field_str(1, family) + field_str(2, f"{start}-{end}")
    for m in glyph_msgs:
        stack += field_bytes(3, m)
    return field_bytes(1, stack)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--font", action="append", required=True, help="نام‌خانواده=مسیر فونت.ttf")
    ap.add_argument("--out", required=True)
    args = ap.parse_args()
    total = 0
    for spec in args.font:
        family, path = spec.split("=", 1)
        face = freetype.Face(path)
        face.set_char_size(0, SIZE * 64, 0, 0)
        outdir = os.path.join(args.out, family)
        os.makedirs(outdir, exist_ok=True)
        count = 0
        for start in range(0, 0x10000, 256):
            data = build_range(face, family, start, start + 255)
            if data is None:
                continue
            with open(os.path.join(outdir, f"{start}-{start + 255}.pbf"), "wb") as f:
                f.write(data)
            count += 1
        print(f"{family}: {count} range files")
        total += count
    print("done:", total)


if __name__ == "__main__":
    main()
