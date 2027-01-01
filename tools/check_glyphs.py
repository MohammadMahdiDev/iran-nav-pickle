#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
بررسی خودکار جهت گلیف‌پک PBF (ضد وارونگی محور Y) + تصویر نمونهٔ برچسب‌های فارسی.

۱) برای چند گلیف نامتقارن (فارسی و لاتین) نقشهٔ SDF را از PBF می‌خواند، داخلِ گلیف
   (مقدار ≥ 192، همان لبهٔ cutoff=0.25 در MapLibre) را با راستر FreeType همان فونت مقایسه
   می‌کند و IoU حالت «درست» را با حالت «وارونهٔ عمودی» و «آینه‌ای افقی» می‌سنجد.
   اگر حالت وارونه/آینه‌ای بهتر بخواند → خطا (exit 1).
۲) برچسب‌های فارسی را مثل MapLibre Native می‌چیند: شکل‌دهی عربی به اشکال نمایشی
   U+FE70..FEFF (arabic_reshaper ≈ u_shapeArabic در ICU) + ترتیب دیداری bidi، سپس
   گلیف‌های SDF را با متریک left/top/advance روی بوم می‌گذارد و کنار رندر مرجع PIL
   در یک PNG ذخیره می‌کند؛ شباهت این دو هم باید از حالت وارونه بیشتر باشد.

اجرا:
  python3 tools/check_glyphs.py --glyphs app/src/main/assets/glyphs/Vazirmatn-Regular \
      --font app/src/main/res/font/vazirmatn_regular.ttf --png build/glyph-check.png
"""
import argparse
import os
import sys

import freetype
import numpy as np
from PIL import Image, ImageDraw, ImageFont

BUFFER = 3
SIZE = 24
TEST_CPS = [0xFE8F, 0xFE91, 0xFEE5, 0xFEF1, 0xFEAD, 0xFEDD, 0x06A9, 0x067E,
            ord("p"), ord("g"), ord("L"), ord("7"), 0x06F7]
LABELS = ["تهران", "خیابان ولیعصر", "بزرگراه محلاتی", "میدان انقلاب", "پارک لاله", "۱۲۳ کیلومتر"]


def read_varint(b, i):
    r = s = 0
    while True:
        c = b[i]; i += 1
        r |= (c & 0x7F) << s; s += 7
        if not c & 0x80:
            return r, i


def fields(b):
    i = 0
    while i < len(b):
        k, i = read_varint(b, i)
        n, t = k >> 3, k & 7
        if t == 0:
            v, i = read_varint(b, i)
        elif t == 2:
            ln, i = read_varint(b, i); v = b[i:i + ln]; i += ln
        elif t == 5:
            v = b[i:i + 4]; i += 4
        elif t == 1:
            v = b[i:i + 8]; i += 8
        else:
            raise ValueError("wire type %d" % t)
        yield n, v


def unzig(v):
    return (v >> 1) ^ -(v & 1)


def load_glyphs(folder):
    out = {}
    for fn in os.listdir(folder):
        if not fn.endswith(".pbf"):
            continue
        data = open(os.path.join(folder, fn), "rb").read()
        for n, stack in fields(data):
            if n != 1:
                continue
            for m, g in fields(stack):
                if m != 3:
                    continue
                d = {"bitmap": b"", "width": 0, "height": 0, "left": 0, "top": 0, "advance": 0}
                for k, v in fields(g):
                    if k == 1: d["id"] = v
                    elif k == 2: d["bitmap"] = bytes(v)
                    elif k == 3: d["width"] = v
                    elif k == 4: d["height"] = v
                    elif k == 5: d["left"] = unzig(v)
                    elif k == 6: d["top"] = unzig(v)
                    elif k == 7: d["advance"] = v
                out[d["id"]] = d
    return out


def sdf_array(g):
    W, H = g["width"] + 2 * BUFFER, g["height"] + 2 * BUFFER
    a = np.frombuffer(g["bitmap"], dtype=np.uint8)
    assert a.size == W * H, "bitmap size %d != %dx%d" % (a.size, W, H)
    return a.reshape(H, W)


def iou(a, b):
    u = np.logical_or(a, b).sum()
    return 1.0 if u == 0 else np.logical_and(a, b).sum() / u


def ft_mask(face, cp, w, h):
    face.load_char(chr(cp), freetype.FT_LOAD_RENDER | freetype.FT_LOAD_NO_HINTING)
    bm = face.glyph.bitmap
    if bm.width == 0 or bm.rows == 0:
        return None
    img = Image.frombytes("L", (bm.width, bm.rows), bytes(bm.buffer)) if bm.pitch == bm.width else \
        Image.fromarray(np.array(bm.buffer, dtype=np.uint8).reshape(bm.rows, bm.pitch)[:, :bm.width])
    return np.array(img.resize((w, h), Image.BILINEAR)) >= 128


def orientation_check(glyphs, face):
    bad = []
    rows = []
    for cp in TEST_CPS:
        g = glyphs.get(cp)
        if not g or not g["width"]:
            bad.append("missing U+%04X" % cp); continue
        sdf = sdf_array(g)
        inside = sdf[BUFFER:-BUFFER, BUFFER:-BUFFER] >= 192
        ref = ft_mask(face, cp, g["width"], g["height"])
        if ref is None:
            continue
        s_ok, s_v, s_h = iou(inside, ref), iou(inside[::-1, :], ref), iou(inside[:, ::-1], ref)
        rows.append("U+%04X ok=%.2f vflip=%.2f hflip=%.2f" % (cp, s_ok, s_v, s_h))
        if not (s_ok > 0.3 and s_ok > s_v + 0.1 and s_ok >= s_h - 0.01):
            bad.append("U+%04X orientation wrong (ok=%.2f vflip=%.2f hflip=%.2f)" % (cp, s_ok, s_v, s_h))
    return rows, bad


def shape(text):
    import arabic_reshaper
    from bidi.algorithm import get_display
    return get_display(arabic_reshaper.reshape(text))


def compose(glyphs, visual, ascender, scale=3):
    pen, items = 0, []
    for ch in visual:
        g = glyphs.get(ord(ch))
        if g is None:
            continue
        items.append((pen, g)); pen += g["advance"]
    Wt, Ht = pen + 2 * BUFFER + 4, SIZE * 2
    base = int(SIZE * 1.3)
    acc = np.zeros((Ht, Wt), dtype=np.float32)
    for x0, g in items:
        if not g["width"]:
            continue
        sdf = sdf_array(g).astype(np.float32)
        x = x0 + g["left"]           # MapLibre: x1 = left - buffer (بوم ما BUFFER+2 جابه‌جا است)
        y = base - (g["top"] + ascender) - BUFFER  # top = ymax - ascender  →  لبهٔ بالای بیت‌مپ
        h, w = sdf.shape
        ys, xs = max(0, y), max(0, x)
        ye, xe = min(Ht, y + h), min(Wt, x + w)
        if ye <= ys or xe <= xs:
            continue
        acc[ys:ye, xs:xe] = np.maximum(acc[ys:ye, xs:xe], sdf[ys - y:ye - y, xs - x:xe - x])
    alpha = np.clip((acc - 192 + 16) / 32.0, 0, 1)   # smoothstep ساده حول لبهٔ 0.75
    img = Image.fromarray((255 - alpha * 255).astype(np.uint8), "L")
    return img.resize((Wt * scale, Ht * scale), Image.BICUBIC), alpha > 0.5


def reference(font_path, visual, size_wh, scale=3):
    W, H = size_wh
    img = Image.new("L", (W, H), 255)
    f = ImageFont.truetype(font_path, SIZE, layout_engine=ImageFont.Layout.BASIC)
    ImageDraw.Draw(img).text((BUFFER, int(SIZE * 1.3)), visual, font=f, fill=0, anchor="ls")
    return img.resize((W * scale, H * scale), Image.BICUBIC), np.array(img) < 128


def bbox_crop(m):
    ys, xs = np.nonzero(m)
    if len(ys) == 0:
        return m
    return m[ys.min():ys.max() + 1, xs.min():xs.max() + 1]


def label_similarity(a, b):
    a, b = bbox_crop(a), bbox_crop(b)
    h, w = max(a.shape[0], b.shape[0]), max(a.shape[1], b.shape[1])
    ra = np.array(Image.fromarray(a.astype(np.uint8) * 255).resize((w, h))) > 127
    rb = np.array(Image.fromarray(b.astype(np.uint8) * 255).resize((w, h))) > 127
    return iou(ra, rb), iou(ra[::-1, :], rb), iou(ra[:, ::-1], rb)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--glyphs", required=True)
    ap.add_argument("--font", required=True)
    ap.add_argument("--png", default=None)
    a = ap.parse_args()
    glyphs = load_glyphs(a.glyphs)
    face = freetype.Face(a.font)
    face.set_char_size(0, SIZE * 64, 0, 0)
    ascender = int(round(face.size.ascender / 64.0))
    print("glyphs:", len(glyphs), "presentation forms FE70-FEFF:",
          sum(1 for c in glyphs if 0xFE70 <= c <= 0xFEFF))
    rows, bad = orientation_check(glyphs, face)
    print("\n".join(rows))
    if sum(1 for c in glyphs if 0xFE70 <= c <= 0xFEFF) < 100:
        bad.append("Arabic presentation forms B missing")
    panels = []
    for t in LABELS:
        vis = shape(t)
        comp, cm = compose(glyphs, vis, ascender)
        ref, rm = reference(a.font, vis, (cm.shape[1], cm.shape[0]))
        s_ok, s_v, s_h = label_similarity(cm, rm)
        print("label %-16s ok=%.2f vflip=%.2f hflip=%.2f" % (t, s_ok, s_v, s_h))
        if not (s_ok > 0.5 and s_ok > s_v and s_ok > s_h):
            bad.append("label '%s' orientation wrong" % t)
        panels.append((comp, ref))
    if a.png:
        W = max(c.width + r.width for c, r in panels) + 40
        H = sum(max(c.height, r.height) for c, r in panels) + 60
        sheet = Image.new("L", (W, H), 255)
        d = ImageDraw.Draw(sheet)
        d.text((10, 5), "left: MapLibre glyph PBF (SDF)   |   right: TTF reference (PIL)", fill=0)
        y = 30
        for c, r in panels:
            sheet.paste(c, (10, y)); sheet.paste(r, (c.width + 30, y))
            y += max(c.height, r.height)
        os.makedirs(os.path.dirname(a.png) or ".", exist_ok=True)
        sheet.save(a.png)
        print("png:", a.png)
    if bad:
        print("FAIL:\n  " + "\n  ".join(bad))
        sys.exit(1)
    print("glyph orientation OK")


if __name__ == "__main__":
    main()
