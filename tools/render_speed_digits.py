#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""رندر ارقام سرعت‌سنج (۰ تا ۲۴۰) با همان فونت و همان هندسهٔ SpeedometerView/SpeedDigits.kt برای بازبینی چشمی در CI.
ثابت‌های حلقهٔ «۰» از SpeedDigits.kt خوانده می‌شوند. خروجی: یک PNG شبکه‌ای + بررسی اینکه «۰» توخالی و درشت است."""
import argparse, re
from PIL import Image, ImageDraw, ImageFont

def consts(kt):
    src = open(kt, encoding="utf-8").read()
    return {k: float(v) for k, v in re.findall(r"const val (ZERO_\w+) = ([\d.]+)f", src)}

def fa(n):
    return str(n).translate(str.maketrans("0123456789", "۰۱۲۳۴۵۶۷۸۹"))

def draw_speed(d, font, size, text, cx, cy, C, color="#F5EFE6"):
    l, t, r, b = font.getbbox("۸", anchor="ls")          # جوهر «۸» نسبت به خط پایه
    ink_h = b - t
    baseline = cy + ink_h / 2 - b
    ink_mid = baseline + t + ink_h / 2
    adv = [C["ZERO_ADVANCE"] * size if ch == "۰" else font.getlength(ch) for ch in text]
    x = cx - sum(adv) / 2
    stroke_txt = max(1, round(size * 0.018 / 2))
    for ch, a in zip(text, adv):
        if ch == "۰":
            s = C["ZERO_STROKE"] * size
            w, h = C["ZERO_OUTER_W"] * size, C["ZERO_OUTER_H"] * size
            mx = x + a / 2
            d.ellipse([mx - w / 2, ink_mid - h / 2, mx + w / 2, ink_mid + h / 2], outline=color, width=round(s))
        else:
            d.text((x, baseline), ch, font=font, fill=color, anchor="ls", stroke_width=stroke_txt, stroke_fill=color)
        x += a

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--font", required=True)
    ap.add_argument("--kt", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--size", type=int, default=96)
    a = ap.parse_args()
    C = consts(a.kt)
    assert {"ZERO_ADVANCE", "ZERO_STROKE", "ZERO_OUTER_W", "ZERO_OUTER_H"} <= set(C), C
    font = ImageFont.truetype(a.font, a.size)
    speeds = [0, 5, 30, 60, 100, 120, 240] + list(range(0, 241, 10))
    cell = int(a.size * 2.6)
    cols = 7
    rows = (len(speeds) + cols - 1) // cols
    im = Image.new("RGB", (cols * cell, rows * cell), "#1B1828")
    d = ImageDraw.Draw(im)
    for i, v in enumerate(speeds):
        cx, cy = (i % cols) * cell + cell / 2, (i // cols) * cell + cell / 2
        d.ellipse([cx - cell * 0.46, cy - cell * 0.46, cx + cell * 0.46, cy + cell * 0.46], outline="#55506a", width=2)
        draw_speed(d, font, a.size, fa(v), cx, cy, C)
    im.save(a.out)
    # بررسی خودکار: وسط حلقهٔ «۰» تنها باید خالی (تیره) و خودِ حلقه دست‌کم ۷۰٪ ارتفاع «۸» باشد
    t = Image.new("L", (cell, cell), 0)
    draw_speed(ImageDraw.Draw(t), font, a.size, "۰", cell / 2, cell / 2, C, color=255)
    bbox = t.getbbox()
    h0 = bbox[3] - bbox[1]
    l, tp, r, b = font.getbbox("۸", anchor="ls")
    cxm, cym = (bbox[0] + bbox[2]) // 2, (bbox[1] + bbox[3]) // 2
    print(f"zero ink h={h0}px, ۸ ink h={b - tp}px, ratio={h0 / (b - tp):.2f}, centre={t.getpixel((cxm, cym))}")
    assert t.getpixel((cxm, cym)) < 40, "۰ must be hollow"
    assert h0 >= 0.70 * (b - tp), "۰ too small"
    print("wrote", a.out)

if __name__ == "__main__":
    main()
