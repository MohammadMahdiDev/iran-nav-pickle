# -*- coding: utf-8 -*-
"""
پیش‌نمایش‌های نهایی «مسیریاب آفلاین ایران» — نسخهٔ ترکیبی هارک + پیکل (۶ تصویر):
  ۱) رانندگی آزاد شب ۱۰۲۴×۶۰۰
  ۲) مدیریت ۳۱ استان ۱۰۲۴×۶۰۰
  ۳) مسیریابی فعال شب ۱۰۲۴×۶۰۰ (دکمهٔ قرمز-مرجانی «پایان مسیر» و اعداد #F4F0EA)
  ۴) رانندگی آزاد روز ۱۰۲۴×۶۰۰
  ۵) نسخهٔ گوشی عمودی ۳۹۰×۸۴۴
  ۶) برگهٔ آیکن‌های ایمنی (دست‌انداز/دوربین/ثبت دستی/فلش خوابیده)
تمام متن‌ها با فونت واقعی وزیرمتن و رندر Chromium/HarfBuzz شکل می‌گیرند.
"""
import json
import math
import os
import sys

import build_previews_base as B

BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.dirname(BASE)
FONTS_CSS = B.FONTS_CSS
fa = B.fa


def b64font(name):
    with open(os.path.join(B.FONT_DIR, name), "rb") as f:
        return __import__("base64").b64encode(f.read()).decode("ascii")


# ------------------------------------------------------------------ icons
ICON_PATHS = {
    "layers": '<path d="M12 3 3 7.8l9 4.8 9-4.8L12 3Z"/><path d="M3 12.2l9 4.8 9-4.8"/><path d="M3 16.4l9 4.8 9-4.8"/>',
    "locate": '<circle cx="12" cy="12" r="6.2"/><path d="M12 2.5v3M12 18.5v3M2.5 12h3M18.5 12h3"/><circle cx="12" cy="12" r="1.7" fill="currentColor" stroke="none"/>',
    "plus": '<path d="M12 5.5v13M5.5 12h13"/>',
    "minus": '<path d="M5.5 12h13"/>',
    "download": '<path d="M12 4v10.5M7.8 10.4 12 14.6l4.2-4.2M5 19.5h14"/>',
    "search": '<circle cx="11" cy="11" r="6.4"/><path d="M15.8 15.8 20.5 20.5"/>',
    "trash": '<path d="M4.5 7h15M9.5 7V4.8h5V7M6.8 7l.9 12.2h8.6L17.2 7M10.2 10.8v5.4M13.8 10.8v5.4"/>',
    "refresh": '<path d="M19.5 12a7.5 7.5 0 1 1-2.2-5.3"/><path d="M19.5 4.5v4h-4"/>',
    "check": '<path d="M5 12.6l4.6 4.6L19 7.4"/>',
    "x": '<path d="M6.5 6.5l11 11M17.5 6.5l-11 11"/>',
    "back_rtl": '<path d="M9.5 5.5 16 12l-6.5 6.5"/>',
    "home": '<path d="M4 11.2 12 4l8 7.2"/><path d="M6.2 9.8v9.7h11.6V9.8"/><path d="M10 19.5v-5.3h4v5.3"/>',
    "turn_right": '<path d="M8.2 20.5V12a5 5 0 0 1 5-5h6.3"/><path d="M15.6 3l4 4-4 4"/>',
    "clock": '<circle cx="12" cy="12" r="8.3"/><path d="M12 7.2v5l3.2 2"/>',
    "compass": '<circle cx="12" cy="12" r="8.5"/><path d="M15.5 8.5l-2 5-5 2 2-5 5-2Z" fill="currentColor" stroke="none"/>',
    "sat": '<circle cx="12" cy="12" r="2.2" fill="currentColor" stroke="none"/><path d="M7.5 12a4.5 4.5 0 0 1 4.5-4.5M16.5 12a4.5 4.5 0 0 0-4.5-4.5" opacity=".95"/><path d="M4.8 12a7.2 7.2 0 0 1 7.2-7.2M19.2 12a7.2 7.2 0 0 0-7.2-7.2" opacity=".55"/>',
    "cube": '<path d="M12 2.8 20.5 7.4v9.2L12 21.2 3.5 16.6V7.4L12 2.8Z"/><path d="M3.5 7.4 12 12l8.5-4.6"/><path d="M12 12v9.2"/><path d="M7.8 5.1l8.4 4.6"/>',
    "settings": '<circle cx="12" cy="12" r="3.2"/><circle cx="12" cy="12" r="7.2"/><path d="M12 2.6v2M12 19.4v2M2.6 12h2M19.4 12h2M5.4 5.4l1.4 1.4M17.2 17.2l1.4 1.4M18.6 5.4l-1.4 1.4M6.8 17.2l-1.4 1.4"/>',
    "record": '<circle cx="12" cy="12" r="8.2"/><path d="M12 8v8M8 12h8"/>',
    "warning": '<path d="M12 3.5 21 19.5H3L12 3.5Z"/><path d="M12 9.5v5"/><circle cx="12" cy="17" r=".9" fill="currentColor" stroke="none"/>',
    "exit": '<path d="M14 4.5H6.5a2 2 0 0 0-2 2v11a2 2 0 0 0 2 2H14"/><path d="M10 12h10.5M17 8.2 20.8 12 17 15.8"/>',
    "camera": '<rect x="4" y="7" width="13.5" height="8" rx="2.2"/><circle cx="10.2" cy="11" r="2.5"/><path d="M17.5 9 20.5 7.5v5.5L17.5 12"/><path d="M10.5 15v4M6 19h9"/>',
    "bump": '<path d="M2.5 17.5H7.5q4.5-9 9 0h5"/><path d="M2.5 20h19"/><path d="M12 3.5 14.8 8.5H9.2L12 3.5Z"/>',
    "map": '<path d="M9 4.5 3.5 6.6v13L9 17.4l6 2.1 5.5-2.1v-13L15 6.6 9 4.5Z"/><path d="M9 4.5v12.9M15 6.6v12.9"/>',
    "volume": '<path d="M4 9.5h3.5L12 5.5v13l-4.5-4H4Z"/><path d="M15 9a4.5 4.5 0 0 1 0 6M17.6 6.8a8 8 0 0 1 0 10.4"/>',
}

EMBLEM_PATHS = {
    "tehran": '<path d="M12 2.8v3.4"/><path d="M9.6 10.5 10.8 8.4h2.4l1.2 2.1-1.2 1.9h-2.4Z"/><path d="M10.8 12.4 9.6 20.5h4.8l-1.2-8.1"/><path d="M7.5 20.5h9M10.6 15.5h2.8"/>',
    "isfahan": '<path d="M5.5 12c1-4.5 4-6.5 6.5-8.2 2.5 1.7 5.5 3.7 6.5 8.2Z"/><path d="M4 12.2h16M7 12.2V20h10v-7.8"/><path d="M10 20v-3.8q2-2.4 4 0V20M5.5 6.2V20M18.5 6.2V20"/>',
    "fars": '<path d="M4.5 6.5h15M7 6.5V18.5M12 6.5V18.5M17 6.5V18.5"/><path d="M5.5 5h3v1.5h-3zM10.5 4.5h3V6.5h-3zM15.5 5h3v1.5h-3z"/><path d="M4.5 18.5h15M3 20.5h18"/>',
    "razavi-khorasan": '<path d="M5 4v16M19 4v16"/><path d="M6.8 12c.7-4.2 3.2-5.8 5.2-7 2 1.2 4.5 2.8 5.2 7Z"/><path d="M6.5 12.2h11M7.5 12.2V20h9v-7.8"/><path d="M10.5 20v-3.5q1.5-2 3 0V20"/><circle cx="12" cy="4.2" r=".9" fill="currentColor" stroke="none"/>',
    "alborz": '<path d="M2.5 20 8.5 8l3.5 5 3.5-6.5L21.5 20Z"/><path d="M8.5 8 7.2 11.2h2.6ZM15.5 6.5 14.2 10h2.6Z"/>',
    "mazandaran": '<circle cx="16.5" cy="6.5" r="2.4"/><path d="M2.5 14q2.5-2.5 5 0t5 0 5 0 4 0"/><path d="M2.5 18.5q2.5-2.5 5 0t5 0 5 0 4 0"/>',
    "khuzestan": '<path d="M12 21q-.8-6 0-11"/><path d="M12 10Q8 6.5 4.5 8.5M12 10q4-3.5 7.5-1.5M12 10Q8.5 4 6 4.5M12 10q3.5-6 6-5.5M12 10V3.5M8 21h8"/>',
    "yazd": '<path d="M7 20V8h10v12Z"/><path d="M7 12h10M10 8v12M14 8v12"/><path d="M5 8h4.5V5.5H7ZM14.5 8H19l-2-2.5h-2.5Z"/><path d="M4 20h16"/>',
    "gilan": '<path d="M4 20q8-3 15 0"/><path d="M12 19q-4-9-7-13 7 1 7 13ZM12 19q4-9 7-13-7 1-7 13Z"/><path d="M12 19V8"/>',
    "map": ICON_PATHS["map"],
}


def icon(name, size=22, stroke=1.8, opacity=1.0):
    path = ICON_PATHS.get(name, ICON_PATHS["map"])
    return (f'<svg class="ic" viewBox="0 0 24 24" width="{size}" height="{size}" fill="none" '
            f'stroke="currentColor" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round" '
            f'opacity="{opacity}">{path}</svg>')


def emblem(pid, size=28, stroke=1.7):
    path = EMBLEM_PATHS.get(pid, EMBLEM_PATHS["map"])
    return (f'<svg class="ic" viewBox="0 0 24 24" width="{size}" height="{size}" fill="none" '
            f'stroke="currentColor" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round">{path}</svg>')


# ------------------------------------------------------------------ themes
TH = {
    "night": dict(
        ground_top="#1A2029", ground_bottom="#0B0E14",
        lane_f="#3D4450", lane_c="#0B0E14", res_f="#444B58", res_c="#0B0E14",
        sec_f="#4C5462", sec_c="#0C1016", art_f="#555D6B", art_c="#0E1219", hwy_f="#5E6675", hwy_c="#0E1219",
        center="#8E96A4", park_f="#123B2B", park_b="#1E5C44", park_t="#7FB89A",
        label_art="#F4F0EA", label_sec="#D9D5CE", label_min="#B9B5AE", label_hwy="#F4F0EA", label_park="#8FC2A4",
        halo="#0B0E14", route_glow="#F19A45", route_core="#FFB866", route_hi="#FFE3BC", route_casing="#3A2A1A",
        glass="rgba(20,23,29,.80)", glass_strong="rgba(19,22,27,.92)", border="rgba(246,217,194,.16)",
        border_strong="rgba(234,181,142,.46)", text="#F4F0EA", text2="#A9A59D", text3="#7E786F",
        accent="#EAB58E", accent_deep="#C98A56", accent_ink="#1B120B", card="rgba(20,23,29,.72)",
        quick1="#F2C9A2", quick2="#C98A56", quick_ink="#1B120B", gauge_fill="#0E1117",
        cam="#D9483B", haz="#F0B24A", badge_ink="#1B120B", shadow="0 10px 26px rgba(0,0,0,.55)",
        page_glow1="rgba(234,181,142,.08)", page_glow2="rgba(120,90,70,.10)", page_bg="#0A0D13",
    ),
    "day": dict(
        ground_top="#EFE6D8", ground_bottom="#DCCEB9",
        lane_f="#FBF7EF", lane_c="#C9B695", res_f="#FFFDF8", res_c="#C6B18F",
        sec_f="#FFFCF5", sec_c="#BFA57F", art_f="#FFFDF8", art_c="#B99E76", hwy_f="#FFFBF3", hwy_c="#A98C63",
        center="#B7A587", park_f="#CDE0B4", park_b="#9FBE86", park_t="#456240",
        label_art="#241A11", label_sec="#35291C", label_min="#544434", label_hwy="#241A11", label_park="#456240",
        halo="#FBF6ED", route_glow="#C0763A", route_core="#E39A55", route_hi="#FFE0B4", route_casing="#FFFFFF",
        glass="rgba(255,253,249,.86)", glass_strong="rgba(255,253,250,.95)", border="rgba(26,20,16,.14)",
        border_strong="rgba(168,100,64,.50)", text="#211A14", text2="#5D5143", text3="#8B7F70",
        accent="#A86440", accent_deep="#8A4E2C", accent_ink="#FFFFFF", card="rgba(255,253,250,.86)",
        quick1="#B97A4B", quick2="#8E5A31", quick_ink="#FFFFFF", gauge_fill="#F9F4EA",
        cam="#C8402F", haz="#D9942B", badge_ink="#FFFFFF", shadow="0 8px 22px rgba(96,68,40,.22)",
        page_glow1="rgba(168,100,64,.10)", page_glow2="rgba(210,180,140,.18)", page_bg="#F1EADF",
    ),
}


# ------------------------------------------------------------------ map renderer (Hark/Pickle)
def path_d(poly):
    return "M " + " L ".join(f"{x:.1f} {y:.1f}" for x, y in poly) + " Z"


def line_d(pts):
    if not pts:
        return ""
    return "M " + " L ".join(f"{x:.1f} {y:.1f}" for x, y in pts)


def map_svg(proj, theme, roads, parks, labels, W, H, route=None, badges=None, extra_defs=""):
    C = TH[theme]
    out = []
    out.append(f'<svg class="mapsvg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" xmlns="http://www.w3.org/2000/svg">')
    out.append("<defs>")
    if theme == "night":
        out.append(f'''<linearGradient id="ground" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stop-color="{C['ground_top']}"/><stop offset="0.35" stop-color="#131820"/>
          <stop offset="0.7" stop-color="#0E1219"/><stop offset="1" stop-color="{C['ground_bottom']}"/></linearGradient>
        <radialGradient id="haze" cx="50%" cy="16%" r="65%">
          <stop offset="0" stop-color="#EAB58E" stop-opacity="0.07"/><stop offset="1" stop-color="#EAB58E" stop-opacity="0"/></radialGradient>''')
    else:
        out.append(f'''<linearGradient id="ground" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stop-color="{C['ground_top']}"/><stop offset="0.4" stop-color="#E9DFCF"/>
          <stop offset="0.75" stop-color="#E1D4C1"/><stop offset="1" stop-color="{C['ground_bottom']}"/></linearGradient>
        <radialGradient id="haze" cx="50%" cy="18%" r="65%">
          <stop offset="0" stop-color="#FFFFFF" stop-opacity="0.45"/><stop offset="1" stop-color="#FFFFFF" stop-opacity="0"/></radialGradient>''')
    out.append(f'<filter id="soft" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur stdDeviation="4"/></filter>')
    out.append(f'<filter id="routeGlow" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur stdDeviation="5"/></filter>')
    out.append(extra_defs)
    out.append("</defs>")
    out.append(f'<rect width="{W}" height="{H}" fill="url(#ground)"/>')
    out.append(f'<rect width="{W}" height="{H}" fill="url(#haze)"/>')

    # parks / water areas
    for park in parks:
        pts = B.catmull(park["pts"], 8, closed=True)
        scr = []
        ok = True
        for (x, y) in pts:
            p = proj.pt(x, y)
            if p is None:
                ok = False
                break
            scr.append((p[0], p[1]))
        if ok and len(scr) > 2:
            d = path_d(scr)
            out.append(f'<path d="{d}" fill="{C["park_f"]}" stroke="{C["park_f"]}" stroke-width="12" stroke-linejoin="round"/>')
            out.append(f'<path d="{d}" fill="none" stroke="{C["park_b"]}" stroke-width="1.4"/>')

    # roads by kind
    order = [("lane", C["lane_f"], C["lane_c"], 1.6, 0.5),
             ("res", C["res_f"], C["res_c"], 1.8, 0.5),
             ("sec", C["sec_f"], C["sec_c"], 2.2, 0.55),
             ("art", C["art_f"], C["art_c"], 2.6, 0.6),
             ("ramp", C["art_f"], C["art_c"], 2.2, 0.55),
             ("hwy", C["hwy_f"], C["hwy_c"], 2.8, 0.5)]
    for kind, fill, casing, cw, minh in order:
        for road in [r for r in roads if r["kind"] == kind]:
            pts = B.catmull(road["points"], road.get("seg", 8))
            lines = []
            if kind == "hwy":
                sep = road.get("sep", 11.0)
                lines = [B.offset_world(pts, sep / 2), B.offset_world(pts, -sep / 2)]
            else:
                lines = [pts]
            w = road["width"]
            for line in lines:
                for poly in B.ribbon(proj, line, w + cw * 2.0, minh):
                    out.append(f'<path d="{path_d(poly)}" fill="{casing}"/>')
            for line in lines:
                for poly in B.ribbon(proj, line, w, minh):
                    out.append(f'<path d="{path_d(poly)}" fill="{fill}"/>')
                # dashed center line
                scr = []
                for (x, y) in line:
                    p = proj.pt(x, y)
                    if p is None:
                        continue
                    if -50 <= p[0] <= W + 50 and -50 <= p[1] <= H + 50:
                        scr.append((p[0], p[1]))
                if len(scr) > 1:
                    out.append(f'<path d="{line_d(scr)}" fill="none" stroke="{C["center"]}" stroke-width="1.35" '
                               f'stroke-dasharray="7 7" stroke-linecap="butt" opacity="{0.9 if theme == "day" else 0.72}"/>')

    # route
    if route:
        pts = B.catmull(route["points"], 12)
        for poly in B.ribbon(proj, pts, route.get("glow_w", 10), 2.4):
            out.append(f'<path d="{path_d(poly)}" fill="{C["route_glow"]}" opacity="0.42" filter="url(#routeGlow)"/>')
        for poly in B.ribbon(proj, pts, route["width"] + 2.8, 2.6):
            out.append(f'<path d="{path_d(poly)}" fill="{C["route_casing"]}" opacity="0.55"/>')
        for poly in B.ribbon(proj, pts, route["width"], 2.2):
            out.append(f'<path d="{path_d(poly)}" fill="{C["route_core"]}"/>')
        for poly in B.ribbon(proj, pts, route["width"] * 0.40, 1.0):
            out.append(f'<path d="{path_d(poly)}" fill="{C["route_hi"]}" opacity="0.95"/>')
        scr = []
        for (x, y) in pts:
            p = proj.pt(x, y)
            if p is not None and -50 <= p[0] <= W + 50 and -50 <= p[1] <= H + 50:
                scr.append((p[0], p[1]))
        if len(scr) > 1:
            out.append(f'<path d="{line_d(scr)}" fill="none" stroke="#FFF8EC" stroke-width="2.0" '
                       f'stroke-dasharray="7 10" stroke-linecap="round" opacity="0.95"/>')

    # labels
    kind_rank = {"park": 1, "min": 1, "sec": 2, "art": 3, "hwy": 4}
    lbl_parts = []
    used = {}
    for lb in sorted(labels, key=lambda d: kind_rank.get(d["kind"], 1)):
        p = proj.pt(lb["x"], lb["y"])
        if p is None:
            continue
        sx, sy, k = p
        if sx < 20 or sx > W - 20 or sy < 50 or sy > H - 14:
            continue
        key = lb["text"]
        if used.get(key, 0) >= 2:
            continue
        used[key] = used.get(key, 0) + 1
        kind = lb["kind"]
        base_size = lb.get("size", {"park": 12, "min": 12, "sec": 13, "art": 16, "hwy": 18}[kind])
        sc = max(0.78, min(1.18, (k / proj.kv) ** 0.32))
        fs = base_size * sc * lb.get("scale", 1.0) * (0.92 if W < 500 else 1.0)
        color = {"park": C["label_park"], "min": C["label_min"], "sec": C["label_sec"],
                 "art": C["label_art"], "hwy": C["label_hwy"]}[kind]
        weight = 700 if kind in ("art", "hwy") else 500
        ang = 0.0
        if "dir" in lb:
            dx, dy = lb["dir"]
            p1 = proj.pt(lb["x"] - dx * 6, lb["y"] - dy * 6)
            p2 = proj.pt(lb["x"] + dx * 6, lb["y"] + dy * 6)
            if p1 and p2:
                ang = math.degrees(math.atan2(p2[1] - p1[1], p2[0] - p1[0]))
                if ang > 90 or ang < -90:
                    ang += 180 if ang < 0 else -180
        op = lb.get("opacity", 0.97 if kind in ("art", "hwy") else 0.9)
        lbl_parts.append(
            f'<g transform="translate({sx:.1f},{sy:.1f}) rotate({ang:.1f})" opacity="{op}">'
            f'<text x="0" y="0" text-anchor="middle" dominant-baseline="central" '
            f'font-family="Vazirmatn" font-size="{fs:.1f}" font-weight="{weight}" '
            f'fill="{color}" stroke="{C["halo"]}" stroke-width="{4.2 if weight == 700 else 3.4}" stroke-linejoin="round" '
            f'paint-order="stroke" style="direction:rtl">{lb["text"]}</text></g>')
    out.append("<g>" + "".join(lbl_parts) + "</g>")

    # badges (hazard / camera / manual)
    if badges:
        for bd in badges:
            p = proj.pt(bd["x"], bd["y"])
            if p is None:
                continue
            sx, sy, k = p
            if sy < 40 or sy > H - 70 or sx < 20 or sx > W - 20:
                continue
            size = bd.get("size", 42) * max(0.8, min(1.12, (k / proj.kv) ** 0.22))
            kind = bd["kind"]
            fill = C["haz"] if kind == "hazard" else C["cam"]
            ink = C["badge_ink"] if kind == "hazard" else "#FFFFFF"
            icon_name = "bump" if kind == "hazard" else "camera"
            half = size / 2
            out.append(f'<g transform="translate({sx:.1f},{sy:.1f})">')
            out.append(f'<rect x="{-half}" y="{-half + 2}" width="{size}" height="{size}" rx="11" fill="rgba(0,0,0,.45)" filter="url(#soft)"/>')
            out.append(f'<line x1="0" y1="{half}" x2="0" y2="{half + 14}" stroke="{C["label_art"]}" stroke-width="2.4" opacity="0.9"/>')
            out.append(f'<rect x="{-half}" y="{-half}" width="{size}" height="{size}" rx="11" fill="{fill}" stroke="#F9F5EE" stroke-width="2.4"/>')
            out.append(f'<g transform="translate({-size*0.31:.1f},{-size*0.31:.1f})" color="{ink}">{icon(icon_name, size * 0.62, 2.0)}</g>')
            if kind == "camera" and bd.get("limit", 0):
                pw = size * 0.78
                out.append(f'<rect x="{-pw/2}" y="{half + 14}" width="{pw}" height="{size*0.50}" rx="9" fill="#F7F3EC"/>')
                out.append(f'<text x="0" y="{half + 14 + size*0.36:.1f}" text-anchor="middle" font-family="Vazirmatn" '
                           f'font-weight="700" font-size="{size*0.33:.1f}" fill="#1B120B">{fa(bd["limit"])}</text>')
            if bd.get("manual"):
                out.append(f'<rect x="{-half + 3}" y="{-half + 3}" width="{size - 6}" height="{size - 6}" rx="8" '
                           f'fill="none" stroke="{C["accent"]}" stroke-width="1.6" opacity="0.9"/>')
            out.append("</g>")
    out.append("</svg>")
    return "\n".join(out)


def vehicle_arrow_html(theme, cx, top, scale=1.0):
    """فلش خوابیده‌تر روی سطح جاده با سایهٔ نرم زیرش — نسخهٔ نهایی Pickle/Hark"""
    if theme == "night":
        l1, l2, r1, r2, rim, glow = "#D08E5C", "#B87848", "#FFE7CC", "#F5C89C", "#FFF9F2", "#EAB58E"
    else:
        l1, l2, r1, r2, rim, glow = "#C17045", "#9A5730", "#E8A878", "#C17045", "#FFFFFF", "#A86440"
    w = 86 * scale
    h = 72 * scale
    return f'''<div class="vehicle" style="left:{cx}px;top:{top}px;width:{w}px;height:{h}px;margin-left:{-w/2:.1f}px;margin-top:{-h/2:.1f}px">
  <svg viewBox="0 0 120 100" width="{w}" height="{h}" style="overflow:visible">
    <defs>
      <radialGradient id="vglow{theme}" cx="50%" cy="50%" r="50%">
        <stop offset="0" stop-color="{glow}" stop-opacity=".28"/><stop offset="1" stop-color="{glow}" stop-opacity="0"/>
      </radialGradient>
      <linearGradient id="vL{theme}" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{l1}"/><stop offset="1" stop-color="{l2}"/></linearGradient>
      <linearGradient id="vR{theme}" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{r1}"/><stop offset="1" stop-color="{r2}"/></linearGradient>
      <filter id="vsh{theme}" x="-40%" y="-40%" width="180%" height="180%"><feGaussianBlur stdDeviation="5"/></filter>
    </defs>
    <ellipse cx="60" cy="54" rx="58" ry="40" fill="url(#vglow{theme})"/>
    <ellipse cx="60" cy="80" rx="36" ry="13" fill="rgba(0,0,0,.55)" filter="url(#vsh{theme})"/>
    <path d="M60 10 L18 86 L60 66 Z" fill="url(#vL{theme})" stroke="{rim}" stroke-width="3" stroke-linejoin="round"/>
    <path d="M60 10 L102 86 L60 66 Z" fill="url(#vR{theme})" stroke="{rim}" stroke-width="3" stroke-linejoin="round"/>
    <path d="M60 10 V66" stroke="{rim}" stroke-width="1.4" opacity=".75"/>
  </svg>
</div>'''


def gauge_cluster(value, limit, theme, size=148, badge=46, pill_text="قفل ماهواره | ۱۱"):
    """سرعت‌سنج دقیقاً با هندسهٔ SpeedGauge.kt (طراحی ۱۶۴×۱۶۶): عدد، واحد و برچسب‌ها بدون برخورد با کمان"""
    C = TH[theme]
    cx, cy, r = 82.0, 80.0, 70.0
    a0, a1 = 135.0, 405.0
    frac = max(0.0, min(1.0, value / 240.0))
    sweep = (a1 - a0) * frac

    def pt(rad, ang):
        ar = math.radians(ang)
        return cx + rad * math.cos(ar), cy + rad * math.sin(ar)

    def arc(rad, s, e):
        x0, y0 = pt(rad, s)
        x1, y1 = pt(rad, e)
        large = 1 if (e - s) > 180 else 0
        return f"M {x0:.2f} {y0:.2f} A {rad} {rad} 0 {large} 1 {x1:.2f} {y1:.2f}"

    ticks = []
    for v in range(0, 241, 20):
        a = a0 + (a1 - a0) * v / 240.0
        major = (v % 60 == 0)
        r_out = r - 8.0
        r_in = r_out - (6.5 if major else 4.0)
        x0, y0 = pt(r_out, a)
        x1, y1 = pt(r_in, a)
        ticks.append(f'<line x1="{x0:.2f}" y1="{y0:.2f}" x2="{x1:.2f}" y2="{y1:.2f}" stroke="{C["text2"]}" '
                     f'stroke-width="{1.5 if major else 0.9}" stroke-linecap="round" opacity="{0.62 if major else 0.34}"/>')
    tipx, tipy = pt(r, a0 + sweep)
    arc_color = C["accent"]
    stops = ('<stop offset="0" stop-color="#B87848"/><stop offset="0.6" stop-color="#EAB58E"/><stop offset="1" stop-color="#FFE9D0"/>'
             if theme == "night" else
             '<stop offset="0" stop-color="#8F4E29"/><stop offset="0.6" stop-color="#B56E45"/><stop offset="1" stop-color="#D08A5A"/>')
    text = fa(value)
    num_size = 46.0 if len(text) >= 3 else 62.0
    if len(text) >= 3:
        num_size = min(num_size, 88.0 * num_size / max(1.0, 0.61 * 3 * num_size))
    baseline = cy + 0.3215 * num_size
    s = size / 164.0
    bw = badge
    return f'''<div class="gauge-cluster" style="width:{size}px;height:{size}px">
  <div class="gauge-disc" style="left:0;top:{size - size}px;width:{size}px;height:{size}px;background:{C['gauge_fill']};border:1px solid {C['border']}"></div>
  <svg viewBox="0 0 164 166" width="{size}" height="{size}" style="position:absolute;left:0;top:0;overflow:visible">
    <defs>
      <linearGradient id="gArc{theme}" x1="0" y1="1" x2="1" y2="0">{stops}</linearGradient>
      <filter id="gGlow{theme}" x="-40%" y="-40%" width="180%" height="180%"><feGaussianBlur stdDeviation="2.4" result="b"/><feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge></filter>
    </defs>
    <circle cx="{cx}" cy="{cy}" r="79" fill="{C['gauge_fill']}" stroke="{C['border']}" stroke-width="1.4"/>
    {''.join(ticks)}
    <path d="{arc(r, a0, a1)}" fill="none" stroke="{C['border']}" stroke-width="4" stroke-linecap="round"/>
    <path d="{arc(r, a0, a0 + sweep)}" fill="none" stroke="url(#gArc{theme})" stroke-width="5" stroke-linecap="round" filter="url(#gGlow{theme})"/>
    <circle cx="{tipx:.2f}" cy="{tipy:.2f}" r="8.5" fill="{arc_color}" opacity="0.18"/>
    <circle cx="{tipx:.2f}" cy="{tipy:.2f}" r="3.6" fill="#FFF1DE"/>
    <text x="{cx}" y="{baseline:.2f}" text-anchor="middle" font-family="Vazirmatn" font-weight="700" font-size="{num_size}" fill="{C['text']}">{text}</text>
    <text x="{cx}" y="129" text-anchor="middle" font-family="Vazirmatn" font-weight="400" font-size="9.6" fill="{C['text2']}">کیلومتر بر ساعت</text>
  </svg>
  <div class="limit-badge" style="width:{bw}px;height:{bw}px;background:{C['cam']};border-color:#F7F3EC">
    <span style="color:#fff;font-size:{bw*0.42:.0f}px">{fa(limit)}</span>
  </div>
</div>'''


def sat_pill_html(theme, text="قفل ماهواره | ۱۱", small=False):
    C = TH[theme]
    fs = 10.5 if small else 11.5
    return f'''<div class="sat-pill glass" style="font-size:{fs}px">
  <span class="accent" style="display:flex">{icon("sat", 13, 1.9)}</span><span>{text}</span>
</div>'''


def pill(theme, content, cls="", style=""):
    return f'<div class="pill glass {cls}" style="{style}">{content}</div>'


def warning_pill(theme, kind, text, small=False):
    C = TH[theme]
    color = C["haz"] if kind == "hazard" else C["cam"]
    ic = "bump" if kind == "hazard" else "camera"
    h = 32 if small else 36
    return (f'<div class="warn-pill" style="height:{h}px;color:{color};border-color:{C["border"]};background:{C["glass"]}">'
            f'{icon(ic, 15 if small else 16, 1.9)}<span>{text}</span></div>')


# ------------------------------------------------------------------ CSS
BASE_CSS = """
*{box-sizing:border-box;margin:0;padding:0}
body{font-family:'Vazirmatn',sans-serif;background:#070A10;color:var(--text);-webkit-font-smoothing:antialiased;
  text-rendering:geometricPrecision;font-feature-settings:"ss01";overflow:hidden}
.screen{position:relative;overflow:hidden;isolation:isolate;width:1024px;height:600px}
.mapsvg{position:absolute;inset:0;display:block}
.vignette{position:absolute;inset:0;pointer-events:none}
.night{--text:#F4F0EA;--text2:#A9A59D;--text3:#7E786F;--accent:#EAB58E;--accent-ink:#1B120B;--border:rgba(246,217,194,.16);
  --border-strong:rgba(234,181,142,.46);--glass:rgba(20,23,29,.80);--glass-strong:rgba(19,22,27,.92);--shadow:0 10px 26px rgba(0,0,0,.5);
  --chip:rgba(16,19,25,.72);--track:rgba(246,217,194,.16)}
.day{--text:#211A14;--text2:#5D5143;--text3:#8B7F70;--accent:#A86440;--accent-ink:#FFFFFF;--border:rgba(26,20,16,.14);
  --border-strong:rgba(168,100,64,.50);--glass:rgba(255,253,249,.86);--glass-strong:rgba(255,253,250,.95);--shadow:0 8px 22px rgba(96,68,40,.20);
  --chip:rgba(255,252,247,.86);--track:rgba(26,20,16,.14)}
.night .vignette{background:radial-gradient(120% 95% at 50% 42%,rgba(0,0,0,0) 55%,rgba(0,0,0,.30) 100%)}
.day .vignette{background:radial-gradient(120% 95% at 50% 42%,rgba(255,255,255,0) 60%,rgba(120,95,65,.08) 100%)}
.ic{display:block;flex:0 0 auto}
.glass{background:var(--glass);border:1px solid var(--border);box-shadow:var(--shadow),inset 0 1px 0 rgba(255,255,255,.05)}
.accent{color:var(--accent)}
.pill{display:inline-flex;align-items:center;gap:7px;border-radius:999px;padding:0 16px;white-space:nowrap;font-weight:700}
/* top-left */
.top-left{position:absolute;top:16px;left:16px;display:flex;align-items:center;gap:8px;direction:ltr}
.top-left .pill{height:36px;font-size:14.5px;color:var(--text)}
.top-left .pill.gps{color:var(--accent);gap:6px}
/* top-right warnings */
.warn-box{position:absolute;top:16px;right:16px;display:flex;flex-direction:column;align-items:flex-end;gap:7px}
.warn-pill{display:inline-flex;align-items:center;gap:6px;border-radius:999px;padding:0 14px;font-size:13.5px;font-weight:700;
  border:1px solid;box-shadow:var(--shadow);white-space:nowrap}
/* left controls */
.ctrl-col{position:absolute;left:16px;top:70px;display:flex;flex-direction:column;align-items:center;gap:10px}
.sqbtn{width:56px;height:56px;border-radius:17px;display:flex;align-items:center;justify-content:center;color:var(--text);
  background:var(--glass);border:1px solid var(--border);box-shadow:var(--shadow);position:relative}
.sqbtn.gold{border-color:var(--border-strong);color:var(--accent)}
.sqbtn.tall{height:68px;flex-direction:column;gap:2px}
.sqbtn small{font-size:9.5px;font-weight:700;color:var(--text);letter-spacing:.1px}
.zoom-group{width:56px;border-radius:17px;overflow:hidden;background:var(--glass);border:1px solid var(--border);box-shadow:var(--shadow)}
.zoom-group .z{width:54px;height:54px;display:flex;align-items:center;justify-content:center;color:var(--text)}
.zoom-group .z + .z{border-top:1px solid var(--border)}
/* bottom elements */
.quick{position:absolute;left:16px;bottom:16px;height:54px;border-radius:27px;display:flex;align-items:center;gap:9px;
  padding:0 24px;font-size:17px;font-weight:800;color:var(--qi);background:linear-gradient(135deg,var(--q1),var(--q2));
  box-shadow:0 10px 24px rgba(0,0,0,.38),inset 0 1px 0 rgba(255,255,255,.35);border:1px solid rgba(255,255,255,.25)}
.street-pill{position:absolute;left:50%;bottom:18px;transform:translateX(-50%);height:46px;border-radius:999px;
  display:flex;align-items:center;justify-content:center;padding:0 28px;font-size:16.5px;font-weight:700;color:var(--text);
  min-width:190px;background:var(--glass);border:1px solid var(--border);box-shadow:var(--shadow)}
.gauge-wrap{position:absolute;right:16px;bottom:10px;display:flex;flex-direction:column;align-items:center}
.gauge-cluster{position:relative}
.gauge-disc{position:absolute;border-radius:50%}
.limit-badge{position:absolute;left:-4px;top:0;border-radius:50%;border:3px solid;display:flex;align-items:center;justify-content:center;
  font-family:'Vazirmatn';font-weight:800;box-shadow:0 4px 12px rgba(0,0,0,.4)}
.sat-pill{display:inline-flex;align-items:center;gap:5px;height:28px;border-radius:999px;padding:0 11px;font-weight:700;
  color:var(--accent);margin-top:3px;border:1px solid var(--border)}
.attr{position:absolute;bottom:2px;left:0;right:0;text-align:center;font-size:8.5px;color:var(--text3);opacity:.8}
.vehicle{position:absolute;pointer-events:none}
/* guidance card (active route) */
.guide{position:absolute;top:16px;left:50%;transform:translateX(-50%);width:660px;height:104px;border-radius:28px;display:flex;align-items:center;gap:16px;
  padding:0 18px;background:var(--glass-strong);border:1px solid var(--border-strong);box-shadow:var(--shadow)}
.guide .ticon{width:74px;height:74px;border-radius:22px;flex:0 0 74px;display:flex;align-items:center;justify-content:center;
  color:#1B120B;background:linear-gradient(145deg,#F6D2B0,#D89A6B 58%,#B9764A);box-shadow:0 0 22px rgba(234,181,142,.38),inset 0 1px 0 rgba(255,255,255,.5)}
.guide .gtext{flex:1;text-align:right}
.guide .g1{font-size:29px;font-weight:800;line-height:1.25;color:var(--text)}
.guide .g2{font-size:16px;color:var(--accent);margin-top:2px;font-weight:600}
.route-alert{position:absolute;top:134px;left:50%;transform:translateX(-50%);height:44px;border-radius:999px;display:flex;align-items:center;gap:8px;
  padding:0 20px;color:#F0B24A;border:1px solid rgba(240,178,74,.55);background:rgba(30,24,14,.82);font-size:14.5px;font-weight:700;box-shadow:var(--shadow)}
.route-alert .sep{opacity:.45;margin:0 4px}
.trip{position:absolute;left:92px;right:210px;bottom:16px;height:92px;border-radius:26px;display:flex;align-items:center;justify-content:space-between;
  padding:0 14px 0 18px;background:var(--glass-strong);border:1px solid var(--border-strong);box-shadow:var(--shadow)}
.trip .stats{display:flex;align-items:center;gap:0;flex:1;justify-content:space-around}
.trip .item{display:flex;flex-direction:column;align-items:center;justify-content:center;min-width:110px}
.trip .v{font-size:22px;font-weight:800;line-height:1.15;color:#F4F0EA;letter-spacing:.2px;text-shadow:0 1px 6px rgba(0,0,0,.35);white-space:nowrap}
.trip .l{font-size:11px;color:#B3AA9D;margin-top:4px;white-space:nowrap}
.trip .sep{width:1px;height:42px;background:rgba(246,217,194,.18)}
.end-btn{display:flex;align-items:center;gap:8px;height:54px;padding:0 20px;border-radius:20px;
  color:#FFB6A5;font-size:14.5px;font-weight:800;white-space:nowrap;
  background:linear-gradient(180deg,rgba(217,100,79,.26),rgba(150,52,38,.22));border:1.5px solid #E57F6B;
  box-shadow:0 6px 16px rgba(0,0,0,.3),inset 0 1px 0 rgba(255,255,255,.08)}
.day .end-btn{color:#B03925;background:linear-gradient(180deg,rgba(217,100,79,.16),rgba(150,52,38,.10));border-color:#C95A45}
/* provinces manager */
.pm-screen{position:relative;width:1024px;height:600px;overflow:hidden;direction:rtl;background:var(--page-bg);color:var(--text)}
.pm-bg{position:absolute;inset:0;background:radial-gradient(70% 60% at 88% 0%,var(--glow1),transparent 70%),
  radial-gradient(60% 55% at 6% 100%,var(--glow2),transparent 70%),linear-gradient(180deg,var(--page-bg),#070A10)}
.day .pm-bg{background:radial-gradient(70% 60% at 88% 0%,var(--glow1),transparent 70%),radial-gradient(60% 55% at 6% 100%,var(--glow2),transparent 70%),linear-gradient(180deg,#F6F1E9,#EAE0D1)}
.pm-wrap{position:absolute;inset:16px 22px 14px 22px;display:flex;flex-direction:column}
.pm-head{display:flex;align-items:center;gap:14px}
.pm-back{width:48px;height:48px;border-radius:16px;display:flex;align-items:center;justify-content:center;flex:0 0 48px}
.pm-title{flex:1;display:flex;flex-direction:column;align-items:flex-start}
.pm-title .t1{font-size:25px;font-weight:800;color:var(--text);line-height:1.25}
.pm-title .t2{font-size:12.5px;color:var(--text2);margin-top:3px}
.filters{display:flex;align-items:center;gap:8px}
.fchip{height:42px;padding:0 19px;border-radius:999px;display:flex;align-items:center;font-size:13.5px;font-weight:700;color:var(--text2);
  background:var(--card);border:1px solid var(--border)}
.fchip.on{background:var(--accent);border-color:var(--accent);color:var(--accent-ink);box-shadow:0 6px 16px rgba(0,0,0,.25)}
.pm-row2{display:flex;align-items:center;gap:14px;margin-top:14px}
.search{flex:1;height:52px;border-radius:20px;display:flex;align-items:center;gap:9px;padding:0 16px;color:var(--text3);font-size:14px;
  background:var(--card);border:1px solid var(--border);box-shadow:var(--shadow)}
.search .ic{color:var(--accent)}
.mem{width:352px;height:56px;border-radius:20px;padding:0 14px;display:flex;align-items:center;gap:12px;background:var(--card);border:1px solid var(--border);box-shadow:var(--shadow)}
.mem .mcol{flex:1;display:flex;flex-direction:column;gap:7px}
.mem .mtop{display:flex;align-items:baseline;justify-content:space-between;font-size:12.5px;color:var(--text)}
.mem .mtop b{font-size:13px;font-weight:700}
.mem .mbar{height:5px;border-radius:3px;background:var(--track);overflow:hidden}
.mem .mfill{height:100%;width:31%;border-radius:3px;background:linear-gradient(90deg,var(--q2),var(--q1))}
.mem .maps{font-size:12px;font-weight:700;color:var(--accent);white-space:nowrap}
.pm-grid{margin-top:12px;display:grid;grid-template-columns:1fr 1fr;gap:12px 18px;direction:rtl}
.pcard{height:84px;border-radius:20px;display:flex;align-items:center;gap:12px;padding:0 12px 0 14px;background:var(--card);
  border:1px solid var(--border);box-shadow:var(--shadow)}
.pcard.installed{border-color:rgba(234,181,142,.40)}
.pcard.downloading{border-color:rgba(234,181,142,.62);background:linear-gradient(90deg,rgba(234,181,142,.09),var(--card) 60%)}
.ptile{width:50px;height:50px;border-radius:14px;flex:0 0 50px;display:flex;align-items:center;justify-content:center;
  color:var(--accent);background:var(--panel,#12151B);border:1px solid var(--border)}
.pinfo{flex:1;min-width:0;display:flex;flex-direction:column;align-items:flex-start;gap:2px}
.pname{font-size:18px;font-weight:800;color:var(--text);line-height:1.3;white-space:nowrap}
.psub{font-size:12px;color:var(--accent);white-space:nowrap}
.psub.avail{color:var(--text2)}
.pextra{font-size:10.5px;color:var(--text3);white-space:nowrap}
.pact{display:flex;align-items:center;gap:8px}
.btn-out{height:42px;padding:0 14px;border-radius:999px;display:flex;align-items:center;gap:6px;font-size:13px;font-weight:700;
  color:var(--text);background:var(--chip);border:1px solid var(--border);white-space:nowrap}
.btn-out .ic{color:var(--text2)}
.btn-gold{height:42px;padding:0 16px;border-radius:999px;display:flex;align-items:center;gap:6px;font-size:14px;font-weight:800;
  color:var(--accent-ink);background:linear-gradient(135deg,var(--q1),var(--q2));border:1px solid rgba(255,255,255,.22);
  box-shadow:0 6px 14px rgba(0,0,0,.28),inset 0 1px 0 rgba(255,255,255,.3);white-space:nowrap}
.ibtn{width:42px;height:42px;border-radius:13px;display:flex;align-items:center;justify-content:center;color:var(--text2);
  background:var(--chip);border:1px solid var(--border)}
.pbar{width:78px;height:5px;border-radius:3px;background:var(--track);overflow:hidden;margin-top:5px}
.pbar i{display:block;height:100%;border-radius:3px;background:linear-gradient(90deg,var(--q2),var(--q1))}
.pm-foot{position:absolute;bottom:4px;left:0;right:0;text-align:center;font-size:10px;color:var(--text3);opacity:.85}
/* phone */
.phone{width:390px;height:844px}
.phone .gps-pill{position:absolute;top:18px;left:14px;height:32px;padding:0 12px;display:flex;align-items:center;gap:6px;
  border-radius:999px;font-size:13px;font-weight:700;color:var(--accent);background:var(--glass);border:1px solid var(--border);box-shadow:var(--shadow)}
.phone .p-topright{position:absolute;top:16px;right:14px;display:flex;flex-direction:column;align-items:flex-end;gap:7px}
.phone .p-street{height:42px;min-width:196px;justify-content:center;border-radius:999px;padding:0 18px;display:flex;align-items:center;
  font-size:15.5px;font-weight:800;color:var(--text);background:var(--glass);border:1px solid var(--border-strong);box-shadow:var(--shadow)}
.phone .p-warn{display:flex;align-items:center;gap:6px;height:32px;padding:0 12px;border-radius:999px;font-size:12px;font-weight:700;
  border:1px solid;background:var(--glass);box-shadow:var(--shadow);white-space:nowrap}
.phone .p-right{position:absolute;right:14px;bottom:192px;display:flex;flex-direction:column;gap:8px;align-items:center}
.phone .p-left{position:absolute;left:14px;bottom:192px;display:flex;flex-direction:column;gap:8px;align-items:center}
.phone .psq{width:46px;height:46px;border-radius:15px;display:flex;align-items:center;justify-content:center;color:var(--text);
  background:var(--glass);border:1px solid var(--border);box-shadow:var(--shadow)}
.phone .psq.gold{border-color:var(--border-strong);color:var(--accent)}
.phone .psq.tall{height:58px;flex-direction:column;gap:2px}
.phone .psq small{font-size:8.2px;font-weight:700;color:var(--text)}
.phone .p-sheet{position:absolute;left:0;right:0;bottom:0;height:182px;border-radius:26px 26px 0 0;background:var(--glass-strong);
  border-top:1px solid var(--border-strong);box-shadow:0 -8px 26px rgba(0,0,0,.4);display:flex;align-items:center;justify-content:space-between;padding:0 14px 8px 10px}
.phone .p-sheet .gaugewrap{display:flex;flex-direction:column;align-items:center}
.phone .p-quick{height:60px;border-radius:30px;display:flex;align-items:center;gap:9px;padding:0 24px;font-size:17px;font-weight:800;
  color:var(--qi);background:linear-gradient(135deg,var(--q1),var(--q2));border:1px solid rgba(255,255,255,.25);
  box-shadow:0 10px 24px rgba(0,0,0,.4),inset 0 1px 0 rgba(255,255,255,.35)}
.phone .limit-badge{left:-2px;top:-2px}
.phone .sat-pill{height:24px;font-size:9.8px;padding:0 9px;margin-top:2px}
/* icons sheet */
.sheet-screen{width:640px;height:380px;position:relative;background:radial-gradient(80% 80% at 50% 0%,#1A2029,#070A10);color:#F4F0EA;overflow:hidden;direction:rtl}
.sheet-title{position:absolute;top:18px;right:24px;font-size:19px;font-weight:800}
.sheet-sub{position:absolute;top:46px;right:24px;font-size:11px;color:#A9A59D}
.sheet-row{position:absolute;top:86px;left:24px;right:24px;display:flex;justify-content:space-around;align-items:flex-start}
.sheet-item{display:flex;flex-direction:column;align-items:center;gap:8px;width:120px;text-align:center}
.sheet-item .lbl{font-size:11.5px;color:#F4F0EA;font-weight:700}
.sheet-item .sub{font-size:9.5px;color:#A9A59D}
.badge-demo{width:52px;height:52px;border-radius:12px;display:flex;align-items:center;justify-content:center;border:2px solid #F9F5EE;box-shadow:0 6px 14px rgba(0,0,0,.45)}
.limit-pill-demo{width:34px;height:22px;border-radius:6px;background:#F7F3EC;color:#1B120B;font-weight:800;font-size:13px;display:flex;align-items:center;justify-content:center;margin-top:2px}
.sheet-foot{position:absolute;bottom:18px;right:24px;left:24px;font-size:10px;color:#7E786F;text-align:center}
"""


def page(body, theme="night", extra_css="", w=1024, h=600):
    C = TH[theme]
    vars_ = (f"--text:{C['text']};--text2:{C['text2']};--text3:{C['text3']};--accent:{C['accent']};--accent-ink:{C['accent_ink']};"
             f"--border:{C['border']};--border-strong:{C['border_strong']};--glass:{C['glass']};--glass-strong:{C['glass_strong']};"
             f"--shadow:{C['shadow']};--chip:{C['glass']};--q1:{C['quick1']};--q2:{C['quick2']};--qi:{C['quick_ink']};"
             f"--card:{C['card']};--panel:#12151B;--page-bg:{C['page_bg']};--glow1:{C['page_glow1']};--glow2:{C['page_glow2']};"
             f"--track:{'rgba(246,217,194,.16)' if theme == 'night' else 'rgba(26,20,16,.14)'}")
    base_bg = "#070A10" if theme == "night" else "#F1EADF"
    return f'''<!DOCTYPE html>
<html lang="fa" dir="rtl">
<head><meta charset="utf-8"><meta name="viewport" content="width={w}, initial-scale=1"><title>iran-nav preview</title>
<style>
{FONTS_CSS}
body{{width:{w}px;height:{h}px;background:{base_bg};}}
{('.' + theme)}{{{vars_}}}
{BASE_CSS}
{extra_css}
</style></head>
<body>{body}</body></html>'''


def top_left_html(theme, with_clock=True):
    C = TH[theme]
    parts = []
    if with_clock:
        parts.append(f'<div class="pill glass" style="height:36px;font-size:14.5px">{fa("00:42")}</div>')
    parts.append(f'<div class="pill glass gps" style="height:36px">{icon("sat", 16, 1.9)}<span>GPS</span></div>')
    return f'<div class="top-left">{"".join(parts)}</div>'


def controls_html(theme, include_volume=False):
    items = [
        f'<div class="sqbtn">{icon("plus", 24, 2.0)}</div>',
        f'<div class="sqbtn">{icon("minus", 24, 2.0)}</div>',
        f'<div class="sqbtn gold">{icon("locate", 24, 1.8)}</div>',
    ]
    if include_volume:
        items.append(f'<div class="sqbtn">{icon("volume", 22, 1.9)}</div>')
    else:
        items.append(f'<div class="sqbtn tall">{icon("cube", 21, 1.8)}<small>۲٫۵ بعدی</small></div>')
    items.append(f'<div class="sqbtn">{icon("layers", 23, 1.75)}</div>')
    items.append(f'<div class="sqbtn">{icon("settings", 21, 1.8)}</div>')
    return f'<div class="ctrl-col">{"".join(items)}</div>'


def quick_html(theme):
    return f'<div class="quick">{icon("warning", 21, 2.1)}<span>ثبت سریع</span></div>'


# ------------------------------------------------------------------ screens
def screen_free(theme):
    W, H = 1024, 600
    proj = B.Proj(phi_deg=46, kv=4.8, s_v=30, veh_sy=404, yc0=240, W=W, H=H)
    roads, buildings, parks, labels = B.free_drive_data()
    badges = [
        dict(x=4, y=172, kind="camera", limit=60),
        dict(x=6, y=92, kind="hazard"),
    ]
    svg = map_svg(proj, theme, roads, parks, labels, W, H, badges=badges)
    C = TH[theme]
    warnings = f'''<div class="warn-box">{warning_pill(theme, "hazard", f'دست‌انداز <span style="opacity:.45">|</span> ۱۸۰ متر')}</div>'''
    body = f'''<div class="screen {theme}" style="--q1:{C['quick1']};--q2:{C['quick2']};--qi:{C['quick_ink']}">
  {svg}
  <div class="vignette"></div>
  {vehicle_arrow_html(theme, W/2, 398, 1.0)}
  {top_left_html(theme)}
  {warnings}
  {controls_html(theme)}
  {quick_html(theme)}
  <div class="street-pill">خیابان ولیعصر</div>
  <div class="gauge-wrap">
    {gauge_cluster(48, 60, theme)}
    {sat_pill_html(theme)}
  </div>
  <div class="attr">داده‌های نقشه © اوپن‌استریت‌مپ</div>
</div>'''
    return page(body, theme)


def screen_route(theme="night"):
    W, H = 1024, 600
    proj = B.Proj(phi_deg=32, kv=6.0, s_v=30, veh_sy=345, yc0=250, W=W, H=H)
    roads, buildings, parks, labels, route = B.route_data()
    # دادهٔ نمونهٔ مسیر (متری) برای قاب‌بندی بهتر در نمای ۲٫۵ بعدی فشرده می‌شود
    sy, sx = 0.25, 0.65
    def sc(p):
        return (p[0] * sx, p[1] * sy)
    roads2 = []
    for r in roads:
        r2 = dict(r)
        r2["points"] = [sc(p) for p in r["points"]]
        roads2.append(r2)
    labels2 = []
    for lb in labels:
        l2 = dict(lb)
        l2["x"] = lb["x"] * sx; l2["y"] = lb["y"] * sy
        l2["size"] = lb.get("size", 14) * 0.9
        labels2.append(l2)
    parks2 = [dict(p, pts=[sc(q) for q in p["pts"]]) for p in parks]
    route = dict(route)
    route["points"] = [sc(p) for p in route["points"]]
    route["width"] = 3.4
    route["glow_w"] = 7.5
    badges = [dict(x=12, y=70, kind="hazard")]
    svg = map_svg(proj, theme, roads2, parks2, labels2, W, H, route=route, badges=badges)
    C = TH[theme]
    body = f'''<div class="screen {theme}" style="--q1:{C['quick1']};--q2:{C['quick2']};--qi:{C['quick_ink']}">
  {svg}
  <div class="vignette"></div>
  {vehicle_arrow_html(theme, W/2, 340, 1.0)}
  {top_left_html(theme)}
  <div class="guide glass">
    <div class="ticon">{icon("turn_right", 40, 2.3)}</div>
    <div class="gtext">
      <div class="g1">۲۵۰ متر دیگر</div>
      <div class="g2">به راست بپیچید <span style="opacity:.4;margin:0 6px">|</span> خیابان ولیعصر</div>
    </div>
  </div>
  <div class="route-alert">{icon("bump", 18, 2.0)}<span>دست‌انداز در ۹۰ متری</span><span class="sep">|</span><span>آرام برانید</span></div>
  {controls_html(theme, include_volume=True)}
  <div class="trip glass">
    <div class="end-btn">{icon("exit", 19, 2.1)}<span>پایان مسیر</span></div>
    <div class="stats">
      <div class="item"><div class="v">۱۸ دقیقه</div><div class="l">زمان باقی‌مانده</div></div>
      <div class="sep"></div>
      <div class="item"><div class="v">۷٫۴ کیلومتر</div><div class="l">مسافت</div></div>
      <div class="sep"></div>
      <div class="item"><div class="v">۰۱:۰۰</div><div class="l">ساعت رسیدن</div></div>
    </div>
  </div>
  <div class="gauge-wrap">
    {gauge_cluster(42, 60, theme)}
    {sat_pill_html(theme)}
  </div>
  <div class="attr">داده‌های نقشه © اوپن‌استریت‌مپ</div>
</div>'''
    # اعداد نوار پایین باید سفید گرم روشن #F4F0EA و کاملاً خوانا باشند
    extra = """.trip .v{color:#F4F0EA !important} .night .trip .v{text-shadow:0 1px 6px rgba(0,0,0,.45)}"""
    return page(body, theme, extra)


def screen_phone(theme="night"):
    W, H = 390, 844
    proj = B.Proj(phi_deg=40, kv=3.9, s_v=30, veh_sy=524, yc0=300, W=W, H=H)
    roads, buildings, parks, labels = B.free_drive_data()
    badges = [dict(x=4, y=172, kind="camera", limit=60, size=40), dict(x=6, y=92, kind="hazard", size=40)]
    svg = map_svg(proj, theme, roads, parks, labels, W, H, badges=badges)
    C = TH[theme]
    body = f'''<div class="screen phone {theme}" style="--q1:{C['quick1']};--q2:{C['quick2']};--qi:{C['quick_ink']}">
  {svg}
  <div class="vignette"></div>
  {vehicle_arrow_html(theme, W/2, 510, 0.88)}
  <div class="gps-pill">{icon("sat", 15, 1.9)}<span>GPS</span></div>
  <div class="p-topright">
    <div class="p-street">خیابان ولیعصر</div>
    <div class="p-warn" style="color:{C['haz']};border-color:{C['border']}">{icon("bump", 14, 1.9)}<span>دست‌انداز <span style="opacity:.45">|</span> ۱۸۰ متر</span></div>
    <div class="p-warn" style="color:{C['cam']};border-color:{C['border']}">{icon("camera", 14, 1.9)}<span>دوربین ۶۰ <span style="opacity:.45">|</span> ۴۵۰ متر</span></div>
  </div>
  <div class="p-left">
    <div class="psq">{icon("layers", 21, 1.8)}</div>
    <div class="psq gold">{icon("locate", 21, 1.8)}</div>
    <div class="psq">{icon("settings", 19, 1.8)}</div>
  </div>
  <div class="p-right">
    <div class="psq">{icon("plus", 21, 2.0)}</div>
    <div class="psq">{icon("minus", 21, 2.0)}</div>
    <div class="psq tall">{icon("cube", 18, 1.8)}<small>۲٫۵ بعدی</small></div>
  </div>
  <div class="p-sheet">
    <div class="gaugewrap">
      {gauge_cluster(48, 60, theme, size=124, badge=38)}
      {sat_pill_html(theme, small=True)}
    </div>
    <div class="p-quick">{icon("warning", 21, 2.1)}<span>ثبت سریع</span></div>
  </div>
</div>'''
    return page(body, theme, w=W, h=H)


def bytes_label(b):
    if b < 1024 * 1024:
        return f"{fa(int(round(b / 1024)))} کیلوبایت"
    return f"{fa(f'{b / (1024 * 1024):.1f}'.replace('.', '٫'))} مگابایت"


def screen_provinces(theme="night"):
    C = TH[theme]
    with open(os.path.join(os.path.dirname(BASE), "..", "data", "provinces.json"), encoding="utf-8") as f:
        cat = {p["id"]: p for p in json.load(f)["provinces"]}
    installed = 2
    downloading = 2
    total = 31
    cards_spec = [
        ("tehran", "installed"), ("alborz", "installed"),
        ("isfahan", "downloading"), ("mazandaran", "downloading"),
        ("fars", "available"), ("razavi-khorasan", "available"),
        ("khuzestan", "available"), ("yazd", "available"),
    ]
    cards = []
    for pid, status in cards_spec:
        pr = cat[pid]
        size = pr["sizeBytes"]
        tile = emblem(pid, 27, 1.7)
        if status == "installed":
            sub = f'نصب‌شده ✓ <span style="opacity:.4;margin:0 4px">|</span> {bytes_label(size)}'
            extra = '<div class="pextra">به‌روز</div>'
            act = f'<div class="btn-out">{icon("refresh", 16, 1.9)}<span>به‌روزرسانی</span></div><div class="ibtn">{icon("trash", 16, 1.8)}</div>'
            cls = "installed"
        elif status == "downloading":
            pct = 64 if pid == "isfahan" else 18
            done = int(size * pct / 100)
            sub = (f'در حال دانلود <span style="opacity:.4;margin:0 4px">|</span> {fa(pct)}٪ '
                   f'<span style="opacity:.4;margin:0 4px">|</span> {bytes_label(done)} از {bytes_label(size)}')
            extra = f'<div class="pbar"><i style="width:{pct}%"></i></div>'
            act = f'<div class="btn-out">{icon("x", 16, 1.9)}<span>لغو</span></div>'
            cls = "downloading"
        else:
            sub = '<span class="psub avail" style="color:var(--text2)">قابل دانلود</span>'
            extra = f'<div class="pextra">{bytes_label(size)}</div>'
            act = f'<div class="btn-gold">{icon("download", 16, 2.0)}<span>دانلود</span></div>'
            cls = "available"
        cards.append(f'''<div class="pcard {cls}">
  <div class="ptile">{tile}</div>
  <div class="pinfo">
    <div class="pname">{pr['nameFa']}</div>
    <div class="psub">{sub}</div>
    {extra}
  </div>
  <div class="pact">{act}</div>
</div>''')
    used_maps = sum(cat[x]["sizeBytes"] for x in ("tehran", "alborz"))
    body = f'''<div class="pm-screen {theme}" style="--text:{C['text']};--text2:{C['text2']};--text3:{C['text3']};--accent:{C['accent']};
  --accent-ink:{C['accent_ink']};--border:{C['border']};--border-strong:{C['border_strong']};--glass:{C['glass']};
  --glass-strong:{C['glass_strong']};--shadow:{C['shadow']};--card:{C['card']};--q1:{C['quick1']};--q2:{C['quick2']};
  --page-bg:{C['page_bg']};--glow1:{C['page_glow1']};--glow2:{C['page_glow2']};
  --track:{'rgba(246,217,194,.16)' if theme == 'night' else 'rgba(26,20,16,.14)'};--panel:{'#12151B' if theme == 'night' else '#F7F1E7'}">
  <div class="pm-bg"></div>
  <div class="pm-wrap">
    <div class="pm-head">
      <div class="pm-back glass">{icon("back_rtl", 21, 2.0)}</div>
      <div class="pm-title">
        <div class="t1">نقشه‌های آفلاین</div>
        <div class="t2">{fa(total)} استان ایران <span style="opacity:.4;margin:0 4px">|</span> {fa(installed)} نصب‌شده <span style="opacity:.4;margin:0 4px">|</span> {fa(downloading)} در حال دانلود</div>
      </div>
      <div class="filters">
        <div class="fchip on">همه</div>
        <div class="fchip">نصب‌شده</div>
        <div class="fchip">در حال دانلود</div>
      </div>
    </div>
    <div class="pm-row2">
      <div class="search">{icon("search", 19, 1.9)}<span>جستجوی استان…</span></div>
      <div class="mem">
        <div class="mcol">
          <div class="mtop"><b>حافظه: ۹٫۶ از ۳۲ گیگابایت</b></div>
          <div class="mbar"><div class="mfill"></div></div>
        </div>
        <div class="maps">نقشه‌ها {bytes_label(used_maps)}</div>
      </div>
    </div>
    <div class="pm-grid">{''.join(cards)}</div>
    <div class="pm-foot">نمایش {fa(len(cards_spec))} از ۳۱ استان · دانلود امن با بررسی SHA-256 از مخزن MohammadMahdiDev/iran-nav-pickle</div>
  </div>
</div>'''
    return f'''<!DOCTYPE html><html lang="fa" dir="rtl"><head><meta charset="utf-8"><title>provinces preview</title>
<style>{FONTS_CSS}
{BASE_CSS}
</style></head><body style="width:1024px;height:600px;background:#070A10">{body}</body></html>'''


def screen_icons():
    body = '''<div class="sheet-screen">
  <div class="sheet-title">نشان‌های ایمنی و جهت‌یابی</div>
  <div class="sheet-sub">دست‌انداز و دوربین سرعت از بستهٔ استان + ثبت دستی آفلاین</div>
  <div class="sheet-row">
    <div class="sheet-item">
      <div class="badge-demo" style="background:#F0B24A;color:#1B120B">''' + icon("bump", 32, 2.0) + '''</div>
      <div class="lbl">دست‌انداز</div>
      <div class="sub">نارنجی • سرعت‌گیر/تخت/لاستیکی</div>
    </div>
    <div class="sheet-item">
      <div class="badge-demo" style="background:#D9483B;color:#fff">''' + icon("camera", 32, 2.0) + '''</div>
      <div class="limit-pill-demo">۶۰</div>
      <div class="lbl">دوربین سرعت</div>
      <div class="sub">قرمز • با قرص محدودیت</div>
    </div>
    <div class="sheet-item">
      <div class="badge-demo" style="background:#D9483B;color:#fff;box-shadow:0 0 0 3px rgba(234,181,142,.55),0 6px 14px rgba(0,0,0,.45)">''' + icon("camera", 32, 2.0) + '''</div>
      <div class="lbl">ثبت دستی</div>
      <div class="sub">حلقهٔ طلایی • ذخیرهٔ محلی</div>
    </div>
    <div class="sheet-item">
      <div style="width:64px;height:64px;display:flex;align-items:center;justify-content:center">
        <svg viewBox="0 0 120 100" width="64" height="54" style="overflow:visible">
          <ellipse cx="60" cy="80" rx="34" ry="12" fill="rgba(0,0,0,.55)" filter="url(#soft)"/>
          <path d="M60 10 L18 86 L60 66 Z" fill="#C98A56" stroke="#FFF9F2" stroke-width="3" stroke-linejoin="round"/>
          <path d="M60 10 L102 86 L60 66 Z" fill="#FFE7CC" stroke="#FFF9F2" stroke-width="3" stroke-linejoin="round"/>
        </svg>
      </div>
      <div class="lbl">فلش خوابیده</div>
      <div class="sub">هم‌راستا با جاده + سایهٔ نرم</div>
    </div>
  </div>
  <div class="sheet-foot">سرعت‌سنج با هندسهٔ SpeedGauge.kt: عدد، «کیلومتر بر ساعت» و «قفل ماهواره» بدون برخورد با خط‌چین‌ها و کمان</div>
</div>'''
    return f'''<!DOCTYPE html><html lang="fa" dir="rtl"><head><meta charset="utf-8"><title>icons preview</title>
<style>{FONTS_CSS}{BASE_CSS}
#soft{{}} </style></head><body style="width:640px;height:380px;background:#070A10">{body}</body></html>'''


def build():
    os.makedirs(OUT, exist_ok=True)
    pages = {
        "preview-1-freedrive-night.html": (screen_free("night"), 1024, 600),
        "preview-2-provinces-manager.html": (screen_provinces("night"), 1024, 600),
        "preview-3-active-route.html": (screen_route("night"), 1024, 600),
        "preview-4-freedrive-day.html": (screen_free("day"), 1024, 600),
        "preview-5-phone-portrait.html": (screen_phone("night"), 390, 844),
        "preview-6-safety-icons.html": (screen_icons(), 640, 380),
    }
    for name, (html, w, h) in pages.items():
        with open(os.path.join(BASE, name), "w", encoding="utf-8") as f:
            f.write(html)
    print("HTML written:", ", ".join(pages.keys()))
    return [(n.replace(".html", ".png"), n, w, h) for n, (html, w, h) in pages.items()]


def render():
    from playwright.sync_api import sync_playwright
    targets = build()
    exe = "/workspace/tmp/chrome/chrome-headless-shell-linux64/chrome-headless-shell"
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path=exe, args=["--force-device-scale-factor=1", "--font-render-hinting=none", "--no-sandbox"])
        for out_name, src, w, h in targets:
            pg = b.new_page(viewport={"width": w, "height": h}, device_scale_factor=1)
            pg.goto("file://" + os.path.join(BASE, src))
            pg.evaluate("document.fonts.ready.then(()=>true)")
            pg.wait_for_timeout(350)
            pg.screenshot(path=os.path.join(OUT, out_name), clip={"x": 0, "y": 0, "width": w, "height": h})
            pg.close()
            print("rendered", out_name, f"{w}x{h}")
        b.close()


if __name__ == "__main__":
    if "--no-render" in sys.argv:
        build()
    else:
        render()
