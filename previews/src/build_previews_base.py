# -*- coding: utf-8 -*-
"""
ساخت پیش‌نمایش‌های طراحی (ماکاپ) اپ «مسیریاب آفلاین iran-nav»
چهار تصویر 1024×600 با فونت واقعی وزیرمتن و شکل‌دهی صحیح فارسی (رندر Chromium/HarfBuzz)
"""
import base64, math, os, random, sys

BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.dirname(BASE)
FONT_DIR = "/workspace/car-launcher/app/src/main/res/font"

W, H = 1024, 600

# ------------------------------------------------------------------ fonts
def b64(path):
    with open(path, "rb") as f:
        return base64.b64encode(f.read()).decode("ascii")

FONT_REG = b64(os.path.join(FONT_DIR, "vazirmatn_regular.ttf"))
FONT_BOLD = b64(os.path.join(FONT_DIR, "vazirmatn_bold.ttf"))

FONTS_CSS = f"""
@font-face {{
  font-family: 'Vazirmatn';
  font-style: normal;
  font-weight: 400;
  src: url(data:font/ttf;base64,{FONT_REG}) format('truetype');
}}
@font-face {{
  font-family: 'Vazirmatn';
  font-style: normal;
  font-weight: 700;
  src: url(data:font/ttf;base64,{FONT_BOLD}) format('truetype');
}}
"""

def fa(x):
    return str(x).translate(str.maketrans("0123456789.", "۰۱۲۳۴۵۶۷۸۹٫"))

# ------------------------------------------------------------------ icons (line icons, 24x24)
ICONS = {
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
    "arrow_right": '<path d="M4.5 12h15M13 5.5l6.5 6.5-6.5 6.5"/>',
    "home": '<path d="M4 11.2 12 4l8 7.2"/><path d="M6.2 9.8v9.7h11.6V9.8"/><path d="M10 19.5v-5.3h4v5.3"/>',
    "turn_right": '<path d="M8.2 20.5V12a5 5 0 0 1 5-5h6.3"/><path d="M15.6 3l4 4-4 4"/>',
    "clock": '<circle cx="12" cy="12" r="8.3"/><path d="M12 7.2v5l3.2 2"/>',
    "compass": '<circle cx="12" cy="12" r="8.5"/><path d="M15.5 8.5l-2 5-5 2 2-5 5-2Z" fill="currentColor" stroke="none"/>',
    "sat": '<circle cx="12" cy="12" r="2.2" fill="currentColor" stroke="none"/><path d="M7.5 12a4.5 4.5 0 0 1 4.5-4.5M16.5 12a4.5 4.5 0 0 0-4.5-4.5" opacity=".9"/><path d="M4.8 12a7.2 7.2 0 0 1 7.2-7.2M19.2 12a7.2 7.2 0 0 0-7.2-7.2" opacity=".55"/>',
    "route": '<circle cx="6" cy="18.2" r="2.2"/><circle cx="18" cy="5.8" r="2.2"/><path d="M8 18.2h4.4a3 3 0 0 0 0-6H11a3 3 0 0 1 0-6h4.6"/>',
    "pin": '<path d="M12 21.2s6.2-5.7 6.2-10.7a6.2 6.2 0 1 0-12.4 0C5.8 15.5 12 21.2 12 21.2Z"/><circle cx="12" cy="10.3" r="2.1"/>',
    "map": '<path d="M9 4.5 3.5 6.6v13L9 17.4l6 2.1 5.5-2.1v-13L15 6.6 9 4.5Zm0 0v12.9m6-10.8v12.9"/>',
}

def icon(name, size=22, stroke=1.8, cls=""):
    return (f'<svg class="ic {cls}" viewBox="0 0 24 24" width="{size}" height="{size}" fill="none" '
            f'stroke="currentColor" stroke-width="{stroke}" stroke-linecap="round" stroke-linejoin="round">'
            f'{ICONS[name]}</svg>')

# ================================================================== perspective map projection
class Proj:
    """دوربین پرسپکتیو روی سطح زمین؛ خودرو در مرکز (x=0,y=0) رو به شمال (+y)."""
    def __init__(self, phi_deg, kv, s_v=30.0, veh_sy=345.0, yc0=250.0, yaw_deg=0.0, W=W, H=H):
        self.phi = math.radians(phi_deg)
        self.s_v = s_v
        self.yc0 = yc0
        self.W, self.H = W, H
        self.yaw = math.radians(yaw_deg)
        self.h = (s_v * math.sin(self.phi) + (veh_sy - yc0) / kv) / math.cos(self.phi)
        zc_v = s_v * math.cos(self.phi) + self.h * math.sin(self.phi)
        self.f = kv * zc_v
        self.kv = kv
        self.veh_sy = veh_sy
        self.horizon_y = yc0 - self.f * math.tan(self.phi)

    def pt(self, x, y):
        cy, sy_ = math.cos(self.yaw), math.sin(self.yaw)
        xr = x * cy - y * sy_
        yr = x * sy_ + y * cy
        s = self.s_v + yr
        zc = s * math.cos(self.phi) + self.h * math.sin(self.phi)
        yc = s * math.sin(self.phi) - self.h * math.cos(self.phi)
        if zc <= 0.5:
            return None
        k = self.f / zc
        sx = self.W / 2 + self.f * xr / zc
        sy = self.yc0 - self.f * yc / zc
        return (sx, sy, k)

    def screen_pt(self, x, y):
        p = self.pt(x, y)
        if p is None:
            return None
        return (p[0], p[1])

# ------------------------------------------------------------------ geometry helpers
def catmull(points, seg=10, closed=False):
    pts = list(points)
    if len(pts) < 2:
        return pts
    if closed:
        p = [pts[-1]] + pts + [pts[0], pts[1]]
    else:
        p = [pts[0]] + pts + [pts[-1]]
    out = []
    for i in range(1, len(p) - 2):
        p0, p1, p2, p3 = p[i - 1], p[i], p[i + 1], p[i + 2]
        for j in range(seg):
            t = j / seg
            t2, t3 = t * t, t * t * t
            x = 0.5 * ((2 * p1[0]) + (-p0[0] + p2[0]) * t + (2 * p0[0] - 5 * p1[0] + 4 * p2[0] - p3[0]) * t2 + (-p0[0] + 3 * p1[0] - 3 * p2[0] + p3[0]) * t3)
            y = 0.5 * ((2 * p1[1]) + (-p0[1] + p2[1]) * t + (2 * p0[1] - 5 * p1[1] + 4 * p2[1] - p3[1]) * t2 + (-p0[1] + 3 * p1[1] - 3 * p2[1] + p3[1]) * t3)
            out.append((x, y))
    if closed:
        out.append(out[0])
    else:
        out.append(pts[-1])
    return out

def offset_world(points, d):
    """offest polyline در دنیای متری به فاصله d (مثبت = سمت چپ جهت حرکت)"""
    n = len(points)
    out = []
    for i in range(n):
        i0 = max(0, i - 1); i1 = min(n - 1, i + 1)
        dx = points[i1][0] - points[i0][0]; dy = points[i1][1] - points[i0][1]
        L = math.hypot(dx, dy) or 1
        nx, ny = -dy / L, dx / L
        out.append((points[i][0] + nx * d, points[i][1] + ny * d))
    return out

def ribbon(proj, points, width_m, min_half=0.55, max_pts=None):
    """نوار پرسپکتیو صحیح: لبه‌ها ابتدا در دنیای متری offset می‌شوند و بعد تصویر می‌شوند
    (جاده‌های شرقی-غربی به خاطر شیب دوربین به‌درستی نازک‌تر دیده می‌شوند)"""
    n = len(points)
    if n < 2:
        return []
    Lw, Rw = [], []
    for i, (px, py) in enumerate(points):
        i0 = max(0, i - 1); i1 = min(n - 1, i + 1)
        dx = points[i1][0] - points[i0][0]; dy = points[i1][1] - points[i0][1]
        dl = math.hypot(dx, dy)
        if dl < 1e-6:
            nx, ny = 1, 0
        else:
            nx, ny = -dy / dl, dx / dl
        pr = proj.pt(px, py)
        hw = width_m * 0.5
        if pr is not None:
            hw = max(hw, min_half / max(pr[2], 1e-3))
        Lw.append((px + nx * hw, py + ny * hw))
        Rw.append((px - nx * hw, py - ny * hw))
    Lp = [proj.pt(q[0], q[1]) for q in Lw]
    Rp = [proj.pt(q[0], q[1]) for q in Rw]
    polys = []
    curL, curR = [], []
    def flush():
        nonlocal curL, curR
        if len(curL) > 1 and len(curL) == len(curR):
            poly = [(p[0], p[1]) for p in curL] + [(p[0], p[1]) for p in reversed(curR)]
            polys.append(poly)
        curL, curR = [], []
    for a, b in zip(Lp, Rp):
        if a is None or b is None:
            flush()
        else:
            curL.append(a); curR.append(b)
    flush()
    return polys

def poly_pts(poly):
    return " ".join(f"{x:.1f},{y:.1f}" for x, y in poly)

def poly_path(poly):
    return "M " + " L ".join(f"{x:.1f} {y:.1f}" for x, y in poly) + " Z"

def decimate(points, step=6):
    if len(points) <= 2:
        return points
    return points[::step] + ([points[-1]] if (len(points) - 1) % step else [])

# ------------------------------------------------------------------ map builder
def build_map(proj, theme, roads, buildings, parks, labels, route=None, pois=None, extra_defs=""):
    """roads: list of dict(points, width, kind) — kind in lane,res,sec,art,hwy,ramp
       labels: list of dict(x,y,text,kind,dir=(dx,dy) optional, size optional, opacity)
    """
    if theme == "night":
        C = dict(
            lane_f="#5A534B", lane_c="#161412",
            res_f="#6E665C", res_c="#151311",
            sec_f="#8B8073", sec_c="#171513",
            art_f="#C8B49C", art_c="#1B1816", art_mid="rgba(246,205,160,.75)",
            hwy_f="#DFC3A2", hwy_c="#1B1816", hwy_mid="#F8D8AE",
            bldg="#1C1917", bldg2="#201C19",
            park_f="#1A2721", park_b="rgba(150,196,166,.22)", park_t="#93B79E",
            label_art="#F7EBDC", label_sec="#DCD2C4", label_min="#BEB3A3", label_hwy="#FFE4C2", label_park="#9CC0A8",
            halo="#141210",
            route_glow="#F19A45", route_core="#FFB866", route_hi="#FFE3BC",
            route_casing="#3A2A1A",
        )
    else:
        C = dict(
            lane_f="#F8F2E8", lane_c="#CEBEA7",
            res_f="#FFFDF8", res_c="#C2AF95",
            sec_f="#FFFCF5", sec_c="#A99273",
            art_f="#FFF9F0", art_c="#96795B", art_mid="rgba(168,100,64,.70)",
            hwy_f="#FBE6C4", hwy_c="#886641", hwy_mid="#B4652B",
            bldg="#E3D6C1", bldg2="#DFD1BA",
            park_f="#CDDBB2", park_b="rgba(84,118,72,.40)", park_t="#456240",
            label_art="#241A11", label_sec="#35291C", label_min="#544434", label_hwy="#3E240D", label_park="#456240",
            halo="#FBF6ED",
            route_glow="#C0763A", route_core="#E39A55", route_hi="#FFE0B4",
            route_casing="#FFFFFF",
        )

    out = []
    out.append(f'<svg class="mapsvg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" xmlns="http://www.w3.org/2000/svg">')
    out.append("<defs>")
    if theme == "night":
        out.append('''<linearGradient id="ground" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stop-color="#3A342E"/><stop offset="0.25" stop-color="#2C2723"/>
          <stop offset="0.58" stop-color="#201C19"/><stop offset="1" stop-color="#171513"/></linearGradient>
        <radialGradient id="haze" cx="50%" cy="20%" r="60%">
          <stop offset="0" stop-color="#EAB58E" stop-opacity="0.085"/><stop offset="1" stop-color="#EAB58E" stop-opacity="0"/></radialGradient>''')
    else:
        out.append('''<linearGradient id="ground" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stop-color="#F4EFE6"/><stop offset="0.3" stop-color="#ECE2D3"/>
          <stop offset="0.65" stop-color="#E5D9C6"/><stop offset="1" stop-color="#DBCDB8"/></linearGradient>
        <radialGradient id="haze" cx="50%" cy="20%" r="60%">
          <stop offset="0" stop-color="#FFFFFF" stop-opacity="0.40"/><stop offset="1" stop-color="#FFFFFF" stop-opacity="0"/></radialGradient>''')
    out.append(f'<filter id="soft" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="0.35"/></filter>')
    out.append(extra_defs)
    out.append("</defs>")
    out.append(f'<rect x="0" y="0" width="{W}" height="{H}" fill="url(#ground)"/>')
    out.append(f'<rect x="0" y="0" width="{W}" height="{H}" fill="url(#haze)"/>')

    # ---- buildings
    if buildings:
        bpaths = []
        for (bx, by, bw, bh, rot) in buildings:
            ca, sa = math.cos(rot), math.sin(rot)
            corners = []
            ok = True
            for sx_, sy_ in ((-bw / 2, -bh / 2), (bw / 2, -bh / 2), (bw / 2, bh / 2), (-bw / 2, bh / 2)):
                wx = bx + sx_ * ca - sy_ * sa
                wy = by + sx_ * sa + sy_ * ca
                p = proj.pt(wx, wy)
                if p is None or p[1] < -40 or p[1] > H + 60:
                    ok = False; break
                corners.append((p[0], p[1]))
            if not ok:
                continue
            fill = C["bldg"] if random.random() < 0.7 else C["bldg2"]
            bpaths.append(f'<path d="{poly_path(corners)}" fill="{fill}"/>')
        out.append('<g opacity="0.95">' + "".join(bpaths) + "</g>")

    # ---- parks
    for park in parks:
        pts = catmull(park["pts"], 6, closed=True)
        scr = []
        ok = True
        for (x, y) in pts:
            p = proj.pt(x, y)
            if p is None:
                ok = False; break
            scr.append((p[0], p[1]))
        if ok and len(scr) > 2:
            out.append(f'<path d="{poly_path(scr)}" fill="{C["park_f"]}" stroke="{C["park_b"]}" stroke-width="1.2"/>')

    # ---- roads (ordered)
    kind_style = {
        "lane": (C["lane_f"], C["lane_c"], 1.1, 0.5),
        "res": (C["res_f"], C["res_c"], 1.3, 0.5),
        "sec": (C["sec_f"], C["sec_c"], 1.5, 0.55),
        "art": (C["art_f"], C["art_c"], 1.7, 0.6),
        "ramp": (C["hwy_f"], C["hwy_c"], 1.6, 0.55),
        "hwy": (C["hwy_f"], C["hwy_c"], 1.8, 0.5),
    }
    order = ["lane", "res", "sec", "art", "ramp", "hwy"]
    for kind in order:
        for road in [r for r in roads if r["kind"] == kind]:
            pts = road.get("pts_s") or catmull(road["points"], road.get("seg", 8))
            fill, casing, cw, minh = kind_style[kind]
            if kind == "hwy":
                # دو خط عبور جدا
                sep = road.get("sep", 11.5)
                w = road["width"]
                left = offset_world(pts, sep / 2)
                right = offset_world(pts, -sep / 2)
                # casing merged
                for line in (left, right):
                    for poly in ribbon(proj, line, w + cw * 2.0, minh):
                        out.append(f'<path d="{poly_path(poly)}" fill="{casing}" opacity="{1 if kind!="lane" else 0.9}"/>')
                for line in (left, right):
                    for poly in ribbon(proj, line, w, minh):
                        out.append(f'<path d="{poly_path(poly)}" fill="{fill}"/>')
                # dashed median
                for poly in ribbon(proj, pts, 1.0, 0.45):
                    out.append(f'<path d="{poly_path(poly)}" fill="{C["hwy_mid"]}" opacity="0.75"/>')
            else:
                pls = ribbon(proj, pts, road["width"] + cw * 2.0, minh)
                for poly in pls:
                    out.append(f'<path d="{poly_path(poly)}" fill="{casing}"/>')
                for poly in ribbon(proj, pts, road["width"], minh):
                    out.append(f'<path d="{poly_path(poly)}" fill="{fill}"/>')
                if kind == "art" and road.get("mid", True):
                    for poly in ribbon(proj, pts, 1.15, 0.45):
                        out.append(f'<path d="{poly_path(poly)}" fill="{C["art_mid"]}" opacity="0.8"/>')

    # ---- route
    if route:
        pts = catmull(route["points"], 10)
        out.append(f'<g filter="url(#routeGlow)" opacity="0.95">')
        for poly in ribbon(proj, pts, route.get("glow_w", 10), 2.4):
            out.append(f'<path d="{poly_path(poly)}" fill="{C["route_glow"]}" opacity="0.62"/>')
        out.append("</g>")
        for poly in ribbon(proj, pts, route["width"] + 2.6, 2.6):
            out.append(f'<path d="{poly_path(poly)}" fill="{C["route_casing"]}" opacity="0.45"/>')
        for poly in ribbon(proj, pts, route["width"], 2.2):
            out.append(f'<path d="{poly_path(poly)}" fill="{C["route_core"]}"/>')
        for poly in ribbon(proj, pts, route["width"] * 0.40, 1.0):
            out.append(f'<path d="{poly_path(poly)}" fill="{C["route_hi"]}" opacity="0.95"/>')
        # فلش‌های جهت مسیر
        for (ax, ay, dx, dy) in route.get("arrows", []):
            p0 = proj.pt(ax, ay); p1 = proj.pt(ax + dx * 8, ay + dy * 8)
            if p0 is None or p1 is None:
                continue
            ang = math.degrees(math.atan2(p1[1] - p0[1], p1[0] - p0[0])) + 90
            sc = max(0.45, min(1.15, p0[2] / 6.0))
            out.append(f'<g transform="translate({p0[0]:.1f},{p0[1]:.1f}) rotate({ang:.1f}) scale({sc:.2f})">'
                       f'<path d="M0 -7 L6 5 L0 2 L-6 5 Z" fill="#FFF6E8" opacity="0.95"/></g>')

    # ---- labels
    lbl_parts = []
    kind_rank = {"park": 1, "min": 1, "sec": 2, "art": 3, "hwy": 4}
    for lb in sorted(labels, key=lambda d: kind_rank.get(d["kind"], 1)):
        p = proj.pt(lb["x"], lb["y"])
        if p is None:
            continue
        sx, sy, k = p
        if sy < 15 or sy > H - 10:
            continue
        kind = lb["kind"]
        base = lb.get("size", {"park": 12, "min": 12, "sec": 13, "art": 16, "hwy": 18}[kind])
        sc = max(0.82, min(1.16, (k / proj.kv) ** 0.32))
        fs = base * sc * lb.get("scale", 1.0)
        color = {"park": C["label_park"], "min": C["label_min"], "sec": C["label_sec"],
                 "art": C["label_art"], "hwy": C["label_hwy"]}[kind]
        weight = 700 if kind in ("art", "hwy") else 500
        weight = 700 if kind in ("art", "hwy") else 400
        ang = 0.0
        if "dir" in lb:
            dx, dy = lb["dir"]
            p1 = proj.pt(lb["x"] - dx * 6, lb["y"] - dy * 6)
            p2 = proj.pt(lb["x"] + dx * 6, lb["y"] + dy * 6)
            if p1 and p2:
                ang = math.degrees(math.atan2(p2[1] - p1[1], p2[0] - p1[0]))
                if ang > 90 or ang < -90:
                    ang += 180 if ang < 0 else -180
        op = lb.get("opacity", 0.96 if kind in ("art", "hwy") else 0.86)
        halo_w = lb.get("halo", 3.7 if kind in ("art", "hwy") else 3.0)
        ls = lb.get("ls", 0.2)
        lbl_parts.append(
            f'<g transform="translate({sx:.1f},{sy:.1f}) rotate({ang:.1f})" opacity="{op}">'
            f'<text x="0" y="0" text-anchor="middle" dominant-baseline="central" '
            f'font-family="Vazirmatn" font-size="{fs:.1f}" font-weight="{weight}" letter-spacing="{ls}" '
            f'fill="{color}" stroke="{C["halo"]}" stroke-width="{halo_w}" stroke-linejoin="round" paint-order="stroke" '
            f'style="direction:rtl">{lb["text"]}</text></g>')
    out.append("<g>" + "".join(lbl_parts) + "</g>")

    # ---- POI pins (drawn as screen-space HTML-like svg groups)
    if pois:
        for poi in pois:
            p = proj.pt(poi["x"], poi["y"])
            if p is None:
                continue
            sx, sy, k = p
            if sy < -20 or sy > H:
                continue
            if poi.get("type") == "pin":
                out.append(f'<g transform="translate({sx:.1f},{sy:.1f})">'
                           f'{poi["svg"]}</g>')
            else:
                r = 11 if poi.get("small") else 14
                out.append(f'<g transform="translate({sx:.1f},{sy:.1f})">'
                           f'<circle r="{r}" fill="rgba(20,17,14,.72)" stroke="rgba(246,217,194,.4)" stroke-width="1.2"/>'
                           f'<g transform="translate(-8,-8)" color="#EAB58E">{icon(poi["icon"], 16, 1.7)}</g></g>')
    out.append("</svg>")
    return "\n".join(out)

# ------------------------------------------------------------------ Tehran-style free drive data
def _free_drive_data_v1(seed=7):
    rnd = random.Random(seed)
    roads = []
    # ---- freeway: یادگار امام (double carriageway)
    hwy_center = [(-760, 405), (-420, 432), (-180, 462), (40, 515), (250, 578), (540, 655), (940, 730)]
    roads.append(dict(kind="hwy", points=hwy_center, width=11.5, sep=12.0, seg=12))
    # ramps
    roads.append(dict(kind="ramp", points=[(-172, 462), (-214, 448), (-232, 421), (-212, 396), (-172, 391), (-136, 408)], width=6.4))
    roads.append(dict(kind="ramp", points=[(-22, 503), (44, 492), (110, 470), (166, 448), (210, 438)], width=6.4))
    # ---- arterials
    roads.append(dict(kind="art", points=[(-760, 352), (-380, 345), (-140, 338), (10, 330), (160, 326), (390, 336), (780, 342)], width=16.5))
    roads.append(dict(kind="art", points=[(-760, 207), (-340, 200), (-100, 196), (0, 190), (120, 192), (330, 205), (780, 216)], width=14.5))
    roads.append(dict(kind="art", points=[(-7, -190), (-2, -60), (0, 0), (-2, 60), (4, 140), (14, 240), (22, 338), (30, 460), (34, 620), (30, 980)], width=16.0))
    # ---- secondary (E-W)
    roads.append(dict(kind="sec", points=[(-480, 97), (-240, 90), (-60, 82), (20, 83), (112, 88), (260, 97), (470, 108)], width=9.5))
    roads.append(dict(kind="sec", points=[(-500, 257), (-240, 250), (-30, 245), (84, 247), (210, 253), (470, 264)], width=10.0))
    roads.append(dict(kind="sec", points=[(-460, 151), (-240, 146), (-90, 143), (60, 148), (230, 158), (470, 172)], width=8.6))
    roads.append(dict(kind="sec", points=[(-190, 21), (-60, 15), (40, 15), (130, 21), (270, 28)], width=7.2))
    roads.append(dict(kind="sec", points=[(118, 52), (300, 60), (450, 68)], width=6.8))
    roads.append(dict(kind="sec", points=[(-280, -17), (-80, -17), (0, -16), (100, -13), (280, -8)], width=10.0))
    # ---- secondary (N-S)
    roads.append(dict(kind="sec", points=[(-238, -200), (-226, -40), (-216, 90), (-206, 210), (-192, 340), (-182, 520), (-152, 780)], width=11.5))
    roads.append(dict(kind="sec", points=[(212, -170), (207, -20), (199, 90), (189, 210), (191, 340), (206, 470), (232, 720), (262, 960)], width=11.5))
    roads.append(dict(kind="sec", points=[(-108, -170), (-101, -30), (-98, 60), (-96, 150), (-90, 260), (-82, 372)], width=8.2))
    roads.append(dict(kind="sec", points=[(94, -170), (100, -20), (105, 80), (98, 180), (96, 280), (100, 372)], width=8.2))
    roads.append(dict(kind="sec", points=[(-362, -70), (-351, 90), (-341, 250), (-331, 430), (-300, 660)], width=8.8))
    # ---- residential lanes
    lanes = [
        [(-186, 52), (-112, 50), (-40, 48)],
        [(30, 42), (150, 45), (196, 47)],
        [(-186, 116), (-110, 114)],
        [(38, 118), (178, 122)],
        [(-380, 121), (-252, 118)],
        [(236, 122), (420, 130)],
        [(-420, 228), (-260, 223), (-120, 221)],
        [(36, 222), (176, 225)],
        [(238, 104), (250, 200)],
        [(-150, 272), (-30, 268)],
        [(112, 276), (300, 282)],
        [(-420, 394), (-230, 389)],
        [(64, 386), (250, 396)],
        [(300, 288), (312, 330)],
        [(-318, 60), (-252, 57)],
        [(36, 300), (170, 303)],
        [(-140, 192), (-120, 120)],
        [(-68, 52), (-62, 15)],
        [(160, 152), (172, 214)],
        [(52, 152), (46, 190)],
    ]
    for ln in lanes:
        roads.append(dict(kind="lane", points=ln, width=5.0))

    # ---- parks
    parks = [
        dict(name="بوستان دانشجو", pts=[(24, 168), (86, 170), (92, 236), (30, 236)]),
        dict(name="", pts=[(-176, 108), (-128, 108), (-126, 160), (-174, 158)]),
        dict(name="", pts=[(238, 330), (300, 332), (306, 388), (244, 386)]),
    ]

    # ---- buildings
    buildings = []
    def fill_band(x0, x1, yc, depth, exclude_x=()):
        x = x0
        while x < x1 - 8:
            w = rnd.uniform(13, 20); h = rnd.uniform(max(8, depth * 0.62), depth)
            cx = x + w / 2
            cy = yc + rnd.uniform(-depth * 0.16, depth * 0.16)
            skip = False
            for (a, b) in exclude_x:
                if a - w / 2 - 2 < cx < b + w / 2 + 2:
                    skip = True; break
            if not skip:
                buildings.append((cx, cy, w, h, rnd.uniform(-0.02, 0.02)))
            x += w + rnd.uniform(5, 9)
    ns_x = [(-252, -204), (-118, -78), (-14, 14), (82, 114), (180, 212), (-372, -330)]
    bands = [
        (-450, 450, 43, 22), (-450, 450, 68, 16),
        (-450, 450, 111, 24), (-450, 450, 136, 14),
        (-450, 450, 176, 14), (-450, 450, 228, 22),
        (-450, 450, 246, 10), (-450, 450, 285, 30), (-450, 450, 315, 22),
        (-450, 450, 372, 20), (-450, 450, 400, 22), (-450, 450, 440, 30),
        (-450, 450, -40, 28), (-450, 450, -72, 22),
    ]
    for (x0, x1, yc, dep) in bands:
        fill_band(x0, x1, yc, dep, exclude_x=ns_x)
    # remove buildings inside parks
    def in_park(cx, cy):
        for pk in parks:
            xs = [p[0] for p in pk["pts"]]; ys = [p[1] for p in pk["pts"]]
            if min(xs) - 6 < cx < max(xs) + 6 and min(ys) - 6 < cy < max(ys) + 6:
                return True
        return False
    buildings = [b for b in buildings if not in_park(b[0], b[1])]

    # ---- labels
    labels = [
        dict(x=-138, y=458, text="بزرگراه یادگار امام", kind="hwy", dir=(1, 0.25), size=18.5, scale=0.95),
        dict(x=150, y=548, text="بزرگراه یادگار امام", kind="hwy", dir=(1, 0.3), size=17, opacity=0.0),
        dict(x=-160, y=338, text="خیابان آزادی", kind="art", dir=(1, -0.02)),
        dict(x=170, y=331, text="خیابان آزادی", kind="art", dir=(1, 0.05), size=14.5),
        dict(x=-165, y=197, text="خیابان انقلاب", kind="art", dir=(1, -0.01)),
        dict(x=150, y=198, text="خیابان انقلاب", kind="art", dir=(1, 0.03), size=14),
        dict(x=4, y=74, text="خیابان ولیعصر", kind="art", dir=(0.03, 1), size=17),
        dict(x=25, y=420, text="خیابان ولیعصر", kind="art", dir=(0.08, 1), size=14),
        dict(x=-212, y=118, text="خیابان کارگر", kind="sec", dir=(0.05, 1), size=12.5),
        dict(x=197, y=106, text="خیابان شریعتی", kind="sec", dir=(0.04, 1), size=12.5),
        dict(x=-98, y=120, text="خیابان فلسطین", kind="sec", dir=(0.03, 1), size=11.5),
        dict(x=102, y=136, text="خیابان قائم", kind="sec", dir=(0.02, 1), size=11.5),
        dict(x=-146, y=89, text="خیابان زرتشت", kind="sec", dir=(1, -0.03), size=12),
        dict(x=290, y=99, text="خیابان زرتشت", kind="sec", dir=(1, 0.04), size=11.5),
        dict(x=-158, y=248, text="خیابان طالقانی", kind="sec", dir=(1, -0.02), size=12.5),
        dict(x=306, y=257, text="خیابان طالقانی", kind="sec", dir=(1, 0.03), size=11.5),
        dict(x=-256, y=147, text="خیابان میرزای شیرازی", kind="sec", dir=(1, 0.01), size=11),
        dict(x=330, y=161, text="خیابان میرزای شیرازی", kind="sec", dir=(1, 0.04), size=10.5),
        dict(x=-72, y=16, text="خیابان بهار", kind="min", dir=(1, -0.02), size=11.5),
        dict(x=268, y=58, text="خیابان نگین", kind="min", dir=(1, 0.03), size=11),
        dict(x=-154, y=-16, text="خیابان جمهوری", kind="sec", dir=(1, 0.01), size=11.5),
        dict(x=-344, y=62, text="خیابان اسکندری", kind="sec", dir=(0.04, 1), size=11),
        dict(x=57, y=204, text="بوستان دانشجو", kind="park", dir=(0, 1), size=11.5),
    ]
    return roads, buildings, parks, labels

def _free_drive_data_v2(seed=7):
    """نقشهٔ خیابان‌های الهام‌گرفته از تهران برای نمای رانندگی آزاد (مختصات متری)"""
    rnd = random.Random(seed)
    roads = []
    # ---- freeway یادگار امام (double carriageway) — نوار بالای صفحه
    hwy_center = [(-620, 201), (-320, 210), (-110, 219), (60, 225), (260, 231), (620, 240)]
    roads.append(dict(kind="hwy", points=hwy_center, width=10.5, sep=11.5, seg=12))
    # ramps
    roads.append(dict(kind="ramp", points=[(74, 224), (110, 215), (142, 223), (132, 238), (98, 241), (72, 236)], width=5.6))
    roads.append(dict(kind="ramp", points=[(-4, 223), (-16, 212), (-14, 200), (-2, 190), (8, 180)], width=5.4))
    # ---- E-W streets
    roads.append(dict(kind="art", points=[(-640, 146.5), (-320, 145.5), (-100, 145), (0, 145.7), (140, 146.5), (340, 148.5), (640, 152)], width=15.5))
    roads.append(dict(kind="art", points=[(-640, 105), (-320, 104.2), (-100, 103.8), (0, 104.3), (140, 105.2), (340, 107.2), (640, 111)], width=14.5))
    roads.append(dict(kind="sec", points=[(-560, 76.5), (-220, 76.0), (-40, 75.8), (120, 76.4), (320, 77.6), (560, 80)], width=10.0))
    roads.append(dict(kind="sec", points=[(-560, 55.4), (-240, 55.0), (-30, 54.8), (130, 55.4), (320, 56.6), (560, 59)], width=8.0))
    roads.append(dict(kind="sec", points=[(-560, 36.0), (-240, 35.6), (-20, 35.5), (140, 36.2), (320, 37.4), (560, 40)], width=9.0))
    roads.append(dict(kind="sec", points=[(-300, 10.9), (-120, 10.5), (30, 10.5), (160, 11.1), (320, 12.2)], width=7.2))
    roads.append(dict(kind="sec", points=[(-560, -12.5), (-240, -12.8), (-20, -12.9), (140, -12.4), (340, -11.4), (560, -9.5)], width=10.0))
    # ---- N-S streets
    roads.append(dict(kind="art", points=[(-5, -90), (-1, -40), (0, -12), (0, 10), (1, 36), (1, 55), (1, 76), (4, 104), (9, 146), (18, 222), (30, 310), (38, 440)], width=14.5))
    roads.append(dict(kind="sec", points=[(-65, -70), (-63, -12), (-62, 10), (-61, 36), (-61, 55), (-62, 76), (-63, 104), (-64, 146), (-66, 200)], width=7.8))
    roads.append(dict(kind="sec", points=[(55, -70), (56, -12), (57, 10), (58, 36), (59, 55), (58, 76), (58, 104), (59, 146), (61, 200)], width=7.8))
    roads.append(dict(kind="sec", points=[(-137, -80), (-134, -12), (-133, 10), (-132, 36), (-131, 55), (-131, 76), (-130, 104), (-129, 146), (-128, 205), (-128, 320)], width=10.0))
    roads.append(dict(kind="sec", points=[(133, -80), (130, -12), (129, 10), (128, 36), (128, 55), (128, 76), (128, 104), (129, 146), (131, 205), (136, 320)], width=10.0))
    roads.append(dict(kind="sec", points=[(-228, -80), (-225, -12), (-224, 36), (-223, 76), (-221, 104), (-219, 146), (-218, 210), (-215, 330)], width=8.5))
    roads.append(dict(kind="sec", points=[(228, -80), (225, -12), (224, 36), (223, 76), (221, 104), (219, 146), (218, 210), (215, 330)], width=8.5))
    # ---- residential lanes (short connectors inside blocks)
    lanes = [
        [(-120, -1), (-68, -1)], [(66, -1), (120, -1)], [(-208, -1), (-142, -1)],
        [(-120, 22), (-68, 22)], [(66, 22), (120, 22)], [(140, 22), (208, 22)], [(-208, 22), (-142, 22)],
        [(-120, 45), (-68, 45)], [(66, 45), (120, 45)], [(-208, 45), (-142, 45)], [(140, 45), (208, 45)], [(-420, 45), (-238, 45)],
        [(-120, 65), (-68, 65)], [(66, 65), (120, 65)], [(140, 65), (208, 65)], [(-420, 65), (-238, 65)],
        [(-120, 89), (-68, 89)], [(66, 89), (120, 89)], [(140, 89), (208, 89)], [(-420, 89), (-238, 89)], [(240, 89), (420, 91)],
        [(-120, 123), (-68, 123)], [(66, 123), (120, 123)], [(140, 123), (208, 123)], [(-420, 123), (-238, 123)], [(240, 124), (420, 127)],
        [(-120, 168), (-68, 168)], [(66, 168), (120, 168)], [(140, 168), (208, 168)], [(-420, 168), (-238, 168)], [(236, 170), (420, 173)],
        [(-300, 26), (-228, 26)], [(242, 26), (320, 27)],
        [(-300, 116), (-228, 116)], [(242, 117), (330, 119)],
    ]
    for ln in lanes:
        roads.append(dict(kind="lane", points=ln, width=4.8))

    # ---- parks
    parks = [
        dict(name="بوستان دانشجو", pts=[(8, 108), (62, 109), (64, 142), (10, 141)]),
        dict(name="", pts=[(-120, 58), (-70, 58), (-70, 73.5), (-120, 73.5)]),
    ]

    # ---- buildings: بلوک‌های کوچک و کم‌رنگ بین خیابان‌ها
    buildings = []
    ns_excl = [(-16, 16), (-70, -55), (50, 65), (-140, -124), (121, 136), (-232, -214), (214, 232)]
    def fill_band(y0, y1):
        depth = y1 - y0
        if depth < 8:
            return
        yc = (y0 + y1) / 2
        x = -470.0
        while x < 450:
            w = rnd.uniform(6.5, 11.0)
            h = rnd.uniform(max(4.0, depth * 0.34), max(5.0, depth * 0.58))
            cx = x + w / 2
            cy = yc + rnd.uniform(-depth * 0.12, depth * 0.12)
            skip = any(a - w / 2 - 2 < cx < b + w / 2 + 2 for a, b in ns_excl)
            if not skip:
                # داخل پارک‌ها نباشد
                for pk in parks:
                    xs = [p[0] for p in pk["pts"]]; ys = [p[1] for p in pk["pts"]]
                    if min(xs) - 4 < cx < max(xs) + 4 and min(ys) - 4 < cy < max(ys) + 4:
                        skip = True
                if not skip:
                    buildings.append((cx, cy, w, h, rnd.uniform(-0.015, 0.015)))
            x += w + rnd.uniform(7, 13)
    for band in [(-10.8, 8.5), (12.2, 33.8), (37.3, 53.8), (56.6, 74.4), (77.6, 102), (106, 143.5), (147.5, 160), (162, 186)]:
        fill_band(*band)

    labels = [
        dict(x=6, y=225, text="بزرگراه یادگار امام", kind="hwy", dir=(1, 0.1), size=17.5, scale=1.0),
        dict(x=-120, y=146.2, text="خیابان آزادی", kind="art", dir=(1, 0.02), size=14.5),
        dict(x=105, y=146.8, text="خیابان آزادی", kind="art", dir=(1, 0.03), size=13.5),
        dict(x=-135, y=104.2, text="خیابان انقلاب", kind="art", dir=(1, 0.01), size=14.5),
        dict(x=102, y=104.8, text="خیابان انقلاب", kind="art", dir=(1, 0.02), size=13.5),
        dict(x=1, y=41, text="خیابان ولیعصر", kind="art", dir=(0.02, 1), size=16),
        dict(x=9, y=184, text="خیابان ولیعصر", kind="art", dir=(0.12, 1), size=12.5),
        dict(x=-88, y=75.8, text="خیابان طالقانی", kind="sec", dir=(1, 0.01), size=12.5),
        dict(x=88, y=76.6, text="خیابان طالقانی", kind="sec", dir=(1, 0.02), size=12),
        dict(x=-86, y=55.0, text="خیابان میرزای شیرازی", kind="sec", dir=(1, 0.01), size=10.8),
        dict(x=72, y=36.0, text="خیابان زرتشت", kind="sec", dir=(1, 0.02), size=11.5),
        dict(x=-160, y=36.2, text="خیابان زرتشت", kind="sec", dir=(1, 0.01), size=11.5),
        dict(x=-62, y=12.5, text="خیابان بهار", kind="sec", dir=(1, 0.02), size=11.5),
        dict(x=60, y=9.5, text="خیابان بهار", kind="sec", dir=(1, 0.02), size=11),
        dict(x=-36, y=-12.2, text="خیابان جمهوری", kind="sec", dir=(1, 0.01), size=11.5),
        dict(x=-61, y=118, text="خیابان فلسطین", kind="sec", dir=(0.01, 1), size=11.5),
        dict(x=58.5, y=126, text="خیابان قائم", kind="sec", dir=(0.01, 1), size=11.5),
        dict(x=-129, y=160, text="خیابان کارگر", kind="sec", dir=(0.04, 1), size=11.5),
        dict(x=129, y=170, text="خیابان شریعتی", kind="sec", dir=(0.04, 1), size=11.5),
        dict(x=36, y=126, text="بوستان دانشجو", kind="park", dir=(0, 1), size=11.5),
    ]
    return roads, buildings, parks, labels


# ------------------------------------------------------------------ free drive v3 (clean flat-ground map)
def free_drive_data(seed=7):
    """نقشهٔ تمیز و کم‌تراکم برای نمای رانندگی آزاد — زمین صاف دودی، خیابان‌های نقره‌ای-طلایی"""
    roads = []
    # ---- بزرگراه یادگار امام (دو خط عبور)
    hwy = [(-660, 226), (-330, 247), (-90, 265), (80, 280), (280, 299), (660, 332)]
    roads.append(dict(kind="hwy", points=hwy, width=7.6, sep=9.5, seg=12))
    # ---- خیابان‌های شرقی-غربی
    roads.append(dict(kind="art", points=[(-660, 176.5), (-320, 176.8), (-100, 176.9), (0, 177), (140, 177.6), (360, 179), (660, 182)], width=9.6))
    roads.append(dict(kind="art", points=[(-660, 119.4), (-320, 119.5), (-100, 119.6), (0, 119.6), (140, 120.2), (360, 121.6), (660, 125)], width=8.8))
    roads.append(dict(kind="sec", points=[(-600, 75.2), (-240, 75.0), (-40, 74.9), (140, 75.4), (360, 76.6), (600, 79)], width=5.6))
    roads.append(dict(kind="sec", points=[(-560, 34.0), (-240, 36.2), (-20, 38.4), (150, 41.2), (360, 45.0), (600, 50.0)], width=5.0))
    roads.append(dict(kind="sec", points=[(-280, 10.2), (-100, 10.0), (40, 10.0), (170, 10.5), (330, 11.5)], width=4.4))
    roads.append(dict(kind="sec", points=[(-520, -14.0), (-220, -14.2), (-20, -14.2), (140, -13.8), (340, -12.8), (560, -11)], width=5.8))
    # ---- خیابان‌های شمالی-جنوبی
    roads.append(dict(kind="art", points=[(-3, -90), (-1, -40), (0, -14), (0, 10), (0.5, 38), (1, 75), (2, 119.6), (3.5, 177), (7, 250), (12, 340), (16, 470)], width=11.0))
    roads.append(dict(kind="sec", points=[(-82, -70), (-80, -14), (-79, 10), (-78, 38), (-78, 75), (-79, 120), (-80, 177), (-82, 250), (-86, 330)], width=5.0))
    roads.append(dict(kind="sec", points=[(75, -70), (73, -14), (72, 10), (72, 38), (72, 75), (71.5, 120), (72, 177), (74, 250), (78, 330)], width=5.0))
    roads.append(dict(kind="sec", points=[(-166, -80), (-163, -14), (-162, 10), (-161, 38), (-160, 75), (-160, 120), (-160, 177), (-160, 255), (-158, 350)], width=6.2))
    roads.append(dict(kind="sec", points=[(161, -80), (158, -14), (157, 10), (157, 38), (156, 75), (155, 120), (155, 177), (156, 255), (158, 350)], width=6.2))
    roads.append(dict(kind="sec", points=[(-286, -80), (-284, -14), (-283, 38), (-282, 75), (-280, 120), (-278, 177), (-276, 255), (-272, 360)], width=5.2))
    roads.append(dict(kind="sec", points=[(286, -80), (284, -14), (283, 38), (282, 75), (280, 120), (278, 177), (276, 255), (272, 360)], width=5.2))
    # ---- کوچه‌ها (بافت فرعی، کم)
    lanes = [
        [(-152, 24), (-90, 24)], [(82, 24), (148, 24)],
        [(-152, 56), (-90, 56)], [(168, 56), (274, 58)],
        [(-152, 97), (-90, 97)], [(168, 97), (274, 99)],
        [(82, 148), (148, 148)], [(168, 148), (274, 151)],
        [(-152, -2), (-90, -2)], [(82, -2), (148, -2)],
        [(-452, 96), (-300, 96)],
    ]
    for ln in lanes:
        roads.append(dict(kind="lane", points=ln, width=3.4))

    parks = [
        dict(name="بوستان دانشجو", pts=[(7, 122), (68, 123), (72, 174), (9, 173)]),
        dict(name="", pts=[(-142, 124), (-96, 124), (-96, 172), (-142, 172)]),
    ]
    buildings = []

    labels = [
        dict(x=25, y=272.5, text="بزرگراه یادگار امام", kind="hwy", dir=(1, 0.085), size=18, scale=1.0),
        dict(x=-128, y=176.8, text="خیابان آزادی", kind="art", dir=(1, 0.02), size=14.5),
        dict(x=150, y=178.2, text="خیابان آزادی", kind="art", dir=(1, 0.03), size=13.5),
        dict(x=-118, y=119.5, text="خیابان انقلاب", kind="art", dir=(1, 0.01), size=14.5),
        dict(x=128, y=120.2, text="خیابان انقلاب", kind="art", dir=(1, 0.02), size=13.5),
        dict(x=1.2, y=52, text="خیابان ولیعصر", kind="art", dir=(0.01, 1), size=16.5),
        dict(x=-118, y=75.1, text="خیابان طالقانی", kind="sec", dir=(1, 0.01), size=13),
        dict(x=96, y=75.6, text="خیابان طالقانی", kind="sec", dir=(1, 0.02), size=12.5),
        dict(x=100, y=40.0, text="خیابان زرتشت", kind="sec", dir=(1, 0.02), size=12.5),
        dict(x=-108, y=36.2, text="خیابان زرتشت", kind="sec", dir=(1, 0.01), size=12.5),
        dict(x=-68, y=10.3, text="خیابان بهار", kind="sec", dir=(1, 0.02), size=12.5),
        dict(x=64, y=10.4, text="خیابان بهار", kind="sec", dir=(1, 0.02), size=12),
        dict(x=-26, y=-14, text="خیابان جمهوری", kind="sec", dir=(1, 0.01), size=12),
        dict(x=-78, y=60, text="خیابان فلسطین", kind="sec", dir=(0.01, 1), size=12.5),
        dict(x=72, y=63, text="خیابان قائم", kind="sec", dir=(0.01, 1), size=12.5),
        dict(x=-160, y=100, text="خیابان کارگر", kind="sec", dir=(0.02, 1), size=12),
        dict(x=155, y=112, text="خیابان شریعتی", kind="sec", dir=(0.02, 1), size=12),
        dict(x=39, y=148, text="بوستان دانشجو", kind="park", size=12.5),
    ]
    return roads, buildings, parks, labels

# ------------------------------------------------------------------ active route map data
def route_data(seed=11):
    rnd = random.Random(seed)
    roads = []
    # current street خیابان انقلاب (vertical in view)
    roads.append(dict(kind="art", points=[(0, -140), (0, -40), (0, 60), (0, 160), (0, 250), (0, 360), (2, 520), (2, 760)], width=9.8))
    # crossing street خیابان ولیعصر (horizontal at y=250)
    roads.append(dict(kind="art", points=[(-760, 240), (-280, 246), (-100, 249), (0, 250), (100, 251), (260, 253), (540, 258), (860, 266)], width=11.0))
    # parallel streets
    roads.append(dict(kind="sec", points=[(-480, 145), (-200, 149), (0, 151), (200, 153), (480, 158)], width=9.5))
    roads.append(dict(kind="sec", points=[(-480, 88), (-200, 90), (0, 91), (200, 92), (480, 95)], width=8.6))
    roads.append(dict(kind="sec", points=[(-420, 48), (-120, 42), (120, 42), (420, 46)], width=7.5))
    roads.append(dict(kind="sec", points=[(-460, -32), (-80, -34), (80, -35), (460, -32)], width=9.0))
    roads.append(dict(kind="sec", points=[(320, 258), (322, 360), (326, 520), (330, 760)], width=9.0))
    roads.append(dict(kind="sec", points=[(-480, 250), (-320, 246), (-320, 380), (-318, 560)], width=8.5))
    # N-S secondary/parallel
    roads.append(dict(kind="sec", points=[(150, -120), (152, 0), (152, 150), (150, 250), (150, 400), (152, 600)], width=10.5))
    roads.append(dict(kind="sec", points=[(-150, -120), (-148, 0), (-149, 150), (-150, 250), (-148, 400), (-145, 600)], width=10.5))
    roads.append(dict(kind="sec", points=[(-470, -90), (-464, 60), (-462, 250), (-455, 520)], width=9.0))
    # lanes
    lanes = [
        [(-140, 60), (-140, 140)], [(60, 55), (60, 86)], [(60, 160), (60, 246)],
        [(200, 100), (200, 240)], [(200, 265), (200, 380)], [(-270, 60), (-270, 240)],
        [(-90, 262), (-90, 420)], [(80, 262), (80, 420)], [(-400, 110), (-160, 112)],
        [(40, 110), (130, 112)], [(40, 200), (130, 202)], [(-400, 200), (-170, 202)],
        [(170, 300), (300, 303)], [(30, 320), (130, 322)], [(30, 400), (130, 402)],
        [(170, 410), (300, 412)], [(-420, 300), (-170, 302)], [(-420, 400), (-170, 402)],
    ]
    for ln in lanes:
        roads.append(dict(kind="lane", points=ln, width=5.2))

    parks = [dict(name="بوستان دانشجو", pts=[(28, 270), (96, 272), (94, 342), (30, 340)])]

    buildings = []
    def fill_band(x0, x1, yc, depth, exclude_x=()):
        x = x0
        while x < x1 - 8:
            w = rnd.uniform(7.0, 12.5); h = rnd.uniform(max(4.5, depth * 0.26), min(13.0, max(5.5, depth * 0.46)))
            cx = x + w / 2; cy = yc + rnd.uniform(-depth * 0.10, depth * 0.10)
            skip = any(a - w / 2 - 2 < cx < b + w / 2 + 2 for a, b in exclude_x)
            if not skip:
                buildings.append((cx, cy, w, h, rnd.uniform(-0.012, 0.012)))
            x += w + rnd.uniform(8, 14)
    ns_x = [(-162, -138), (-12, 12), (140, 164), (308, 332), (-480, -448)]
    bands = [(-450, 450, -28, 56), (-450, 450, 8, 46), (-450, 450, 64, 36), (-450, 450, 118, 44),
             (-450, 450, 178, 55), (-450, 450, 290, 60), (-450, 450, 368, 70), (-450, 450, 465, 90)]
    for (x0, x1, yc, dep) in bands:
        fill_band(x0, x1, yc, dep, exclude_x=ns_x)
    def in_park(cx, cy):
        for pk in parks:
            xs = [p[0] for p in pk["pts"]]; ys = [p[1] for p in pk["pts"]]
            if min(xs) - 5 < cx < max(xs) + 5 and min(ys) - 5 < cy < max(ys) + 5:
                return True
        return False
    buildings = []

    # route: straight to y≈230 then right turn onto ولیعصر, east (+x)
    route_pts = [(0, -34), (0, 20), (0, 80), (0, 150), (0, 208)]
    # corner quadratic
    p0 = (0, 208); pc = (0, 250); p1 = (42, 251)
    for i in range(1, 9):
        t = i / 8
        x = (1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * pc[0] + t * t * p1[0]
        y = (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * pc[1] + t * t * p1[1]
        route_pts.append((x, y))
    route_pts += [(90, 252), (160, 252), (240, 254), (330, 256), (430, 258), (560, 262)]
    route = dict(points=route_pts, width=4.2, glow_w=9.5, arrows=[(0, 36, 0, 1), (0, 96, 0, 1), (0, 166, 0, 1), (150, 252, 1, 0)])

    labels = [
        dict(x=11, y=112, text="خیابان انقلاب", kind="art", dir=(0, 1), size=16.5),
        dict(x=0, y=196, text="خیابان انقلاب", kind="art", dir=(0, 1), size=12.5, opacity=0.0),
        dict(x=150, y=243, text="خیابان ولیعصر", kind="art", dir=(1, 0.02), size=16.5),
        dict(x=-250, y=242, text="خیابان ولیعصر", kind="art", dir=(1, 0.01), size=14.5),
        dict(x=152, y=120, text="خیابان شریعتی", kind="sec", dir=(0, 1), size=12),
        dict(x=-149, y=120, text="خیابان فلسطین", kind="sec", dir=(0, 1), size=12),
        dict(x=-215, y=149, text="خیابان طالقانی", kind="sec", dir=(1, 0.01), size=12),
        dict(x=92, y=43, text="خیابان بهار", kind="min", dir=(1, 0.01), size=11),
    ]
    return roads, buildings, parks, labels, route

# ------------------------------------------------------------------ route pin & poi svg
def dest_pin_svg(theme="night"):
    if theme == "night":
        c1, c2, ring = "#FFE3C0", "#EAB58E", "rgba(20,16,13,.9)"
        fill = "#1A1410"
        txt = "#FFE6C8"
    else:
        c1, c2, ring = "#B5653A", "#8A4E2C", "rgba(255,255,255,.95)"
        fill = "#FFFBF5"
        txt = "#7A4223"
    return f'''
<g>
  <ellipse cx="0" cy="2" rx="13" ry="5" fill="rgba(0,0,0,.45)" filter="url(#soft)"/>
  <circle cx="0" cy="0" r="23" fill="none" stroke="{c1}" stroke-width="1.2" opacity="0.45"/>
  <circle cx="0" cy="0" r="18.5" fill="{ring}" opacity="0.9"/>
  <circle cx="0" cy="0" r="15.5" fill="{fill}" stroke="{c1}" stroke-width="1.9"/>
  <g transform="translate(-9,-9)" color="{c1}">{icon("home", 18, 2.0)}</g>
  <g transform="translate(25,-2)">
    <rect x="-8" y="-14" width="66" height="27" rx="13.5" fill="rgba(20,17,14,.86)" stroke="rgba(246,217,194,.40)" stroke-width="1"/>
    <text x="25" y="-0.5" text-anchor="middle" dominant-baseline="central" font-family="Vazirmatn" font-weight="700" font-size="13.5" fill="{txt}">خانه</text>
  </g>
</g>'''

# map points of interest for free drive (small fuel/parking icons like reference screenshot)
def poi_icons(proj_pts, theme):
    out = ""
    for (x, y, ic) in proj_pts:
        out += ic
    return out

# ================================================================== HTML / CSS
BASE_CSS = """
*{box-sizing:border-box;margin:0;padding:0}
html,body{width:1024px;height:600px;overflow:hidden}
body{font-family:'Vazirmatn',sans-serif;background:#0B0A0A;color:var(--text);-webkit-font-smoothing:antialiased;
     text-rendering:geometricPrecision;font-feature-settings:"ss01";}
.screen{position:relative;width:1024px;height:600px;overflow:hidden;isolation:isolate}
.mapsvg{position:absolute;inset:0;display:block}
.vignette{position:absolute;inset:0;pointer-events:none}
.night{--bg-top:#0E0D0D;--bg-bot:#09090A;--glass:rgba(23,20,17,.72);--glass-strong:rgba(18,15,13,.88);
  --border:rgba(246,217,194,.16);--border-strong:rgba(234,181,142,.46);--text:#F4F0EA;--text2:#B3AA9D;--text3:#8B8377;
  --accent:#EAB58E;--accent-deep:#C68A5C;--accent-ink:#1B120B;--shadow:0 10px 26px rgba(0,0,0,.5);
  --chip:rgba(20,17,15,.62);--divider:rgba(246,217,194,.14);--track:rgba(246,217,194,.16);--ok:#7FD9A8;}
.day{--bg-top:#F4EFE8;--bg-bot:#E6DCD0;--glass:rgba(255,253,249,.86);--glass-strong:rgba(255,253,250,.94);
  --border:rgba(26,20,16,.14);--border-strong:rgba(168,100,64,.50);--text:#211A14;--text2:#5D5143;--text3:#8B7F70;
  --accent:#A86440;--accent-deep:#8A4E2C;--accent-ink:#FFFFFF;--shadow:0 8px 22px rgba(96,68,40,.20);
  --chip:rgba(255,252,247,.86);--divider:rgba(26,20,16,.12);--track:rgba(26,20,16,.14);--ok:#2F8F63;}
.night .vignette{background:radial-gradient(120% 90% at 50% 42%,rgba(0,0,0,0) 50%,rgba(0,0,0,.28) 100%)}
.day .vignette{background:radial-gradient(120% 90% at 50% 42%,rgba(255,255,255,0) 55%,rgba(120,95,65,.10) 100%)}
.glass{background:var(--glass);backdrop-filter:blur(16px) saturate(1.15);-webkit-backdrop-filter:blur(16px) saturate(1.15);
  border:1px solid var(--border);box-shadow:var(--shadow), inset 0 1px 0 rgba(255,255,255,.06)}
.ic{display:block;flex:0 0 auto}
.pill{display:inline-flex;align-items:center;gap:7px;height:38px;padding:0 14px;border-radius:19px;font-size:13.5px;
  color:var(--text2);white-space:nowrap}
.pill b{color:var(--text);font-weight:700;font-size:14px}
.pill .dot{width:7px;height:7px;border-radius:50%;background:var(--ok);box-shadow:0 0 8px var(--ok)}
.pill .gold{color:var(--accent)}
/* ---------- top chips ---------- */
.top-right{position:absolute;top:16px;right:18px;display:flex;align-items:center;gap:10px}
.mode-chip{display:flex;align-items:center;gap:9px;height:42px;padding:0 16px 0 15px;border-radius:21px;font-size:15px;font-weight:700;color:var(--text)}
.mode-chip .emb{width:26px;height:26px;border-radius:50%;display:flex;align-items:center;justify-content:center;color:var(--accent);
  background:radial-gradient(circle at 35% 30%,rgba(234,181,142,.28),rgba(234,181,142,.06));border:1px solid var(--border-strong)}
.top-left{position:absolute;top:16px;left:18px;display:flex;align-items:center;gap:8px}
/* ---------- map controls ---------- */
.ctrl-col{position:absolute;top:120px;right:22px;display:flex;flex-direction:column;gap:12px;align-items:center;width:56px}
.cbtn{width:56px;height:56px;border-radius:50%;display:flex;align-items:center;justify-content:center;color:var(--text);position:relative}
.cbtn.gold{border-color:var(--border-strong);color:var(--accent)}
.cbtn small{font-size:12.5px;font-weight:700;letter-spacing:.2px}
.zoom{width:56px;border-radius:28px;display:flex;flex-direction:column;align-items:center;overflow:hidden}
.zoom .z{width:56px;height:56px;display:flex;align-items:center;justify-content:center;color:var(--text)}
.zoom .z + .z{border-top:1px solid var(--divider)}
.caption{position:absolute;right:88px;display:flex;align-items:center;height:56px;font-size:12.5px;color:var(--text2);opacity:0;transition:none}
/* ---------- speed gauge ---------- */
.gauge{position:absolute;left:20px;bottom:20px;width:148px;height:148px;border-radius:50%;display:flex;align-items:center;justify-content:center}
.gauge .disc{position:absolute;inset:0;border-radius:50%}
.gauge svg{position:absolute;inset:0;overflow:visible}
.gauge .num{position:relative;font-size:40px;font-weight:700;line-height:1;letter-spacing:-.5px;color:var(--text);margin-top:-10px;
  text-shadow:0 2px 10px rgba(0,0,0,.35)}
.day .gauge .num{text-shadow:none}
.gauge .unit{position:absolute;top:97px;left:0;right:0;text-align:center;font-size:10px;color:var(--text2);letter-spacing:.1px;white-space:nowrap}
/* ---------- offline dock button ---------- */
.dock-btn{position:absolute;left:50%;bottom:18px;transform:translateX(-50%);height:54px;padding:0 22px 0 18px;border-radius:27px;
  display:flex;align-items:center;gap:11px;font-size:16px;font-weight:700;color:var(--accent);border-color:var(--border-strong)}
.dock-btn .emb{width:32px;height:32px;border-radius:50%;display:flex;align-items:center;justify-content:center;background:rgba(234,181,142,.14);color:var(--accent)}
.dock-btn .kbd{font-size:11px;color:var(--text3);font-weight:400;margin-right:2px}
/* ---------- attribution ---------- */
.attr{position:absolute;right:20px;bottom:16px;font-size:10px;color:var(--text3);opacity:.85;background:var(--chip);
  padding:3px 8px;border-radius:8px;border:1px solid var(--border)}
/* ---------- guidance card ---------- */
.guide{position:absolute;top:14px;left:50%;transform:translateX(-50%);width:604px;height:100px;border-radius:26px;display:flex;align-items:center;
  padding:0 16px 0 16px;gap:14px;background:var(--glass-strong);border:1px solid var(--border-strong)}
.guide .ticon{width:70px;height:70px;border-radius:50%;flex:0 0 70px;display:flex;align-items:center;justify-content:center;color:var(--accent-ink);
  background:linear-gradient(145deg,#F6D2B0,#D89A6B 55%,#B9764A);box-shadow:0 0 22px rgba(234,181,142,.45), inset 0 1px 0 rgba(255,255,255,.5)}
.guide .gtext{flex:1;min-width:0}
.guide .g1{font-size:23.5px;font-weight:700;line-height:1.3;color:var(--text);white-space:nowrap}
.guide .g2{font-size:15px;color:var(--accent);margin-top:3px;display:flex;align-items:center;gap:6px}
.guide .gnext{flex:0 0 auto;font-size:11.5px;color:var(--text3);text-align:center;line-height:1.55;background:var(--chip);
  border:1px solid var(--border);border-radius:14px;padding:7px 10px;white-space:nowrap}
.guide .gnext b{display:block;color:var(--text);font-size:12px;font-weight:700}
/* ---------- trip bottom card ---------- */
.trip{position:absolute;left:50%;bottom:18px;transform:translateX(-50%);height:66px;border-radius:24px;display:flex;align-items:center;padding:0 12px 0 14px;gap:0}
.trip .item{display:flex;flex-direction:column;align-items:center;justify-content:center;padding:0 16px;min-width:96px}
.trip .v{font-size:19px;font-weight:700;line-height:1.15;white-space:nowrap}
.trip .v.gold{color:var(--accent)}
.trip .l{font-size:10.5px;color:var(--text3);margin-top:2px;white-space:nowrap}
.trip .sep{width:1px;height:34px;background:var(--divider)}
.trip .end{display:flex;align-items:center;gap:6px;height:40px;padding:0 14px;border-radius:20px;margin-right:4px;
  border:1px solid rgba(226,120,96,.55);color:#F0A28E;font-size:13px;font-weight:700;background:rgba(210,90,60,.12)}
.day .trip .end{color:#B4472E;background:rgba(200,80,50,.08)}
"""

def gauge_html(value, maxv=240, extra_cls="", theme="night"):
    frac = max(0.0, min(1.0, value / maxv))
    cx = cy = 80.0
    r = 59.0
    a0, a1 = 135.0, 405.0
    def pt(a):
        ar = math.radians(a)
        return cx + r * math.cos(ar), cy + r * math.sin(ar)
    def arc(a_start, a_end):
        x0, y0 = pt(a_start); x1, y1 = pt(a_end)
        large = 1 if (a_end - a_start) > 180 else 0
        return f"M {x0:.2f} {y0:.2f} A {r} {r} 0 {large} 1 {x1:.2f} {y1:.2f}"
    sweep = (a1 - a0) * frac
    ticks = []
    for v in range(0, 241, 20):
        a = a0 + (v / 240.0) * (a1 - a0)
        major = (v % 60 == 0)
        r_out = 50.0
        r_in = 43.5 if major else 46.5
        ar = math.radians(a)
        x0, y0 = cx + r_out * math.cos(ar), cy + r_out * math.sin(ar)
        x1, y1 = cx + r_in * math.cos(ar), cy + r_in * math.sin(ar)
        ticks.append(f'<line x1="{x0:.2f}" y1="{y0:.2f}" x2="{x1:.2f}" y2="{y1:.2f}" stroke="currentColor" stroke-width="{1.5 if major else 0.9}" stroke-linecap="round" opacity="{0.5 if major else 0.26}"/>')
    tipx, tipy = pt(a0 + sweep)
    if theme == "night":
        stops = '<stop offset="0" stop-color="#B87848"/><stop offset="0.55" stop-color="#EAB58E"/><stop offset="1" stop-color="#FFE9D0"/>'
        tip = "#FFF1DE"
    else:
        stops = '<stop offset="0" stop-color="#8F4E29"/><stop offset="0.55" stop-color="#B56E45"/><stop offset="1" stop-color="#D08A5A"/>'
        tip = "#FFEAD2"
    svg = f'''<svg viewBox="0 0 160 160" width="160" height="160">
  <defs>
    <linearGradient id="gArc" x1="0" y1="1" x2="1" y2="0">{stops}</linearGradient>
    <filter id="gGlow" x="-40%" y="-40%" width="180%" height="180%">
      <feGaussianBlur stdDeviation="2.4" result="b"/><feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge>
    </filter>
  </defs>
  <g color="var(--text2)">{''.join(ticks)}</g>
  <path d="{arc(a0, a1)}" fill="none" stroke="var(--track)" stroke-width="4.6" stroke-linecap="round"/>
  <path d="{arc(a0, a0 + sweep)}" fill="none" stroke="url(#gArc)" stroke-width="5.2" stroke-linecap="round" filter="url(#gGlow)"/>
  <circle cx="{tipx:.2f}" cy="{tipy:.2f}" r="3.8" fill="{tip}" filter="url(#gGlow)"/>
</svg>'''
    return f'''<div class="gauge glass {extra_cls}">
  <div class="disc"></div>
  {svg}
  <div class="num">{fa(value)}</div>
  <div class="unit">کیلومتر بر ساعت</div>
</div>'''

def vehicle_arrow(theme="night"):
    """فلش جهت‌یابی سه‌بعدی درخشان در مرکز"""
    if theme == "night":
        hl, l1, l2, rim, glow = "#FFFFFF", "#FFE7CC", "#D08E5C", "#FFF9F2", "rgba(240,170,110,.62)"
    else:
        hl, l1, l2, rim, glow = "#FFFFFF", "#C17045", "#8F4F2C", "#8A4E2C", "rgba(168,100,64,.42)"
    return f'''<div class="vehicle" style="position:absolute;left:512px;top:348px;transform:translate(-50%,-60%);width:116px;height:124px;pointer-events:none">
  <svg viewBox="0 0 116 124" width="116" height="124" style="overflow:visible;filter:drop-shadow(0 10px 12px rgba(0,0,0,.55))">
    <defs>
      <radialGradient id="vglow" cx="50%" cy="50%" r="50%">
        <stop offset="0" stop-color="{glow}"/><stop offset="1" stop-color="{glow}" stop-opacity="0"/>
      </radialGradient>
      <linearGradient id="vL" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0" stop-color="{l1}"/><stop offset="1" stop-color="{l2}"/>
      </linearGradient>
      <linearGradient id="vR" x1="1" y1="0" x2="0" y2="1">
        <stop offset="0" stop-color="{hl}"/><stop offset="1" stop-color="{l1}"/>
      </linearGradient>
      <filter id="vblur" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="5"/></filter>
    </defs>
    <ellipse cx="58" cy="96" rx="54" ry="22" fill="url(#vglow)"/>
    <ellipse cx="58" cy="98" rx="30" ry="10" fill="rgba(0,0,0,.5)" filter="url(#vblur)"/>
    <path d="M58 8 L94 94 L58 76 Z" fill="url(#vR)" stroke="{rim}" stroke-width="2.4" stroke-linejoin="round"/>
    <path d="M58 8 L22 94 L58 76 Z" fill="url(#vL)" stroke="{rim}" stroke-width="2.4" stroke-linejoin="round"/>
    <path d="M58 18 L84 84 L58 71 Z" fill="rgba(255,255,255,.22)"/>
    <path d="M58 8 L58 76" stroke="{rim}" stroke-width="1.6" opacity=".9"/>
  </svg>
</div>'''

def compass_ring_svg():
    return ""

# ================================================================== screens
def screen_free(theme):
    proj = Proj(phi_deg=46, kv=4.8, s_v=30, veh_sy=345, yc0=250, yaw_deg=0)
    roads, buildings, parks, labels = free_drive_data()
    svg = build_map(proj, theme, roads, buildings, parks, labels)

    mode_label = "رانندگی آزاد"
    speed = 64 if theme == "night" else 52
    clock = "۲۱:۴۱" if theme == "night" else "۱۰:۲۵"

    top = f'''
  <div class="top-right">
    <div class="mode-chip glass"><span class="emb">{icon("compass", 17, 1.7)}</span>{mode_label}</div>
  </div>
  <div class="top-left">
    <div class="pill glass"><span class="dot"></span>قفل ماهواره</div>
    <div class="pill glass"><b>تهران</b> آفلاین{icon("map", 16, 1.7)}</div>
    <div class="pill glass"><span>{clock}</span></div>
  </div>'''

    ctrls = f'''
  <div class="ctrl-col">
    <div class="cbtn glass gold" title="لایه‌ها">{icon("layers", 23, 1.75)}</div>
    <div class="cbtn glass"><small>۲٫۵D</small></div>
    <div class="cbtn glass">{icon("locate", 24, 1.8)}</div>
    <div class="zoom glass">
      <div class="z">{icon("plus", 24, 2.0)}</div>
      <div class="z">{icon("minus", 24, 2.0)}</div>
    </div>
  </div>'''

    dock = f'''
  <div class="dock-btn glass">
    <span class="emb">{icon("download", 18, 1.9)}</span>نقشه‌های آفلاین
  </div>'''

    return f'''<div class="screen {theme}">
  {svg}
  <div class="vignette"></div>
  {vehicle_arrow(theme)}
  {top}
  {ctrls}
  {gauge_html(speed, theme=theme)}
  {dock}
  <div class="attr">داده‌های نقشه: اوپن‌استریت‌مپ</div>
</div>'''

def screen_route(theme="night"):
    proj = Proj(phi_deg=32, kv=6.0, s_v=30, veh_sy=345, yc0=250, yaw_deg=0)
    roads, buildings, parks, labels, route = route_data()
    # destination pin at (300,254)
    pin_probe = proj.pt(300, 254)
    dest_svg = dest_pin_svg(theme)
    pois = [dict(x=300, y=254, type="pin", svg=dest_svg)]
    # sky/horizon extra: gradient used by global ground; add horizon glow band
    extra_defs = '''
    <linearGradient id="sky" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="#09090A"/><stop offset="0.75" stop-color="#0D0C0B"/><stop offset="1" stop-color="#1C1815"/>
    </linearGradient>'''
    svg = build_map(proj, theme, roads, buildings, parks, labels, route=route, pois=pois, extra_defs=extra_defs)
    # horizon sky overlay: simple rect gradient above horizon_y
    hy = proj.horizon_y
    sky = f'''<svg style="position:absolute;left:0;top:0" width="1024" height="{max(0, int(hy)+2)}" viewBox="0 0 1024 {max(1,int(hy)+2)}" preserveAspectRatio="none">
      <defs><linearGradient id="skyg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#080808"/><stop offset="0.62" stop-color="#0E0C0B"/><stop offset="1" stop-color="#241D18"/></linearGradient></defs>
      <rect x="0" y="0" width="1024" height="{max(1,int(hy)+2)}" fill="url(#skyg)"/>
    </svg>'''

    top = f'''
  <div class="top-right">
    <div class="mode-chip glass"><span class="emb">{icon("route", 17, 1.8)}</span>مسیریابی فعال</div>
  </div>
  <div class="top-left">
    <div class="pill glass"><span class="dot"></span>قفل ماهواره</div>
    <div class="pill glass"><span>۲۱:۴۸</span></div>
  </div>'''

    guide = f'''
  <div class="guide glass">
    <div class="ticon">{icon("turn_right", 38, 2.2)}</div>
    <div class="gtext">
      <div class="g1">۲۵۰ متر دیگر به راست بپیچید</div>
      <div class="g2">{icon("route", 15, 1.8)}<span>خیابان ولیعصر</span></div>
    </div>
    <div class="gnext">سپس<b>۱٫۲ کیلومتر مستقیم</b></div>
  </div>'''

    ctrls = f'''
  <div class="ctrl-col" style="top:150px">
    <div class="cbtn glass gold">{icon("layers", 23, 1.75)}</div>
    <div class="cbtn glass"><small>۲٫۵D</small></div>
    <div class="cbtn glass">{icon("locate", 24, 1.8)}</div>
    <div class="zoom glass">
      <div class="z">{icon("plus", 24, 2.0)}</div>
      <div class="z">{icon("minus", 24, 2.0)}</div>
    </div>
  </div>'''

    trip = f'''
  <div class="trip glass">
    <div class="item"><div class="v gold">۶ دقیقه</div><div class="l">زمان باقی‌مانده</div></div>
    <div class="sep"></div>
    <div class="item"><div class="v">۲٫۴ کیلومتر</div><div class="l">مسافت باقی‌مانده</div></div>
    <div class="sep"></div>
    <div class="item"><div class="v">۲۱:۴۸</div><div class="l">زمان رسیدن</div></div>
    <div class="sep"></div>
    <div class="end">{icon("x", 15, 2.2)}<span>پایان مسیر</span></div>
  </div>'''

    return f'''<div class="screen {theme}">
  {svg}
  {sky}
  <div class="vignette"></div>
  {vehicle_arrow(theme)}
  {top}
  {guide}
  {ctrls}
  {gauge_html(38, theme=theme)}
  {trip}
  <div class="attr">داده‌های نقشه: اوپن‌استریت‌مپ</div>
</div>'''

PROVINCES = [
    # (name, status, mb, progress)
    ("تهران", "installed", 86, 0),
    ("البرز", "downloading", 24, 62),
    ("اصفهان", "available", 74, 0),
    ("فارس", "available", 68, 0),
    ("خراسان رضوی", "available", 79, 0),
    ("آذربایجان شرقی", "available", 48, 0),
    ("خوزستان", "available", 52, 0),
    ("مازندران", "available", 39, 0),
    ("کرمان", "available", 55, 0),
    ("آذربایجان غربی", "available", 44, 0),
    ("گیلان", "available", 32, 0),
    ("سیستان و بلوچستان", "available", 41, 0),
]

def province_card(name, status, mb, prog):
    if status == "installed":
        sub = f"{fa(mb)} مگابایت · روی نقشه فعال"
        left = f'''<div class="st-chip ok">{icon("check", 14, 2.2)}نصب‌شده</div>
        <div class="abtn" title="به‌روزرسانی">{icon("refresh", 17, 1.9)}</div>
        <div class="abtn danger" title="حذف">{icon("trash", 17, 1.8)}</div>'''
        cls = "installed"
    elif status == "downloading":
        done = round(mb * prog / 100)
        sub = f"در حال دانلود · {fa(done)} از {fa(mb)} مگابایت"
        left = f'''<div class="prog-wrap"><div class="pct">{fa(prog)}٪</div>
          <div class="pbar"><div class="pfill" style="width:{prog}%"></div></div></div>
        <div class="abtn" title="لغو">{icon("x", 17, 2.0)}</div>'''
        cls = "downloading"
    else:
        sub = f"{fa(mb)} مگابایت"
        left = f'''<div class="dl-btn">{icon("download", 16, 2.0)}<span>دانلود</span></div>'''
        cls = "available"
    return f'''<div class="pcard glass {cls}">
  <div class="pinfo"><div class="pname">{name}</div><div class="psub">{sub}</div></div>
  <div class="pact">{left}</div>
</div>'''

EXTRA_PROV_CSS = """
.pcard{height:60px;border-radius:18px;display:flex;align-items:center;justify-content:space-between;padding:0 12px 0 14px;gap:8px}
.pcard.installed{border-color:rgba(127,217,168,.38);background:linear-gradient(90deg,rgba(127,217,168,.09),var(--glass) 55%)}
.pcard.downloading{border-color:var(--border-strong);background:linear-gradient(90deg,rgba(234,181,142,.10),var(--glass) 55%)}
.pinfo{min-width:0}
.pname{font-size:17px;font-weight:700;color:var(--text);line-height:1.3;white-space:nowrap}
.psub{font-size:11.5px;color:var(--text2);margin-top:1px;white-space:nowrap}
.pact{display:flex;align-items:center;gap:7px}
.st-chip{display:flex;align-items:center;gap:5px;height:30px;padding:0 11px;border-radius:15px;font-size:12.5px;font-weight:700;white-space:nowrap}
.st-chip.ok{color:#8FE3B7;background:rgba(127,217,168,.12);border:1px solid rgba(127,217,168,.42)}
.abtn{width:32px;height:32px;border-radius:50%;display:flex;align-items:center;justify-content:center;color:var(--text2);border:1px solid var(--border);background:rgba(255,255,255,.03)}
.abtn.danger{color:#E9A08C;border-color:rgba(226,120,96,.35)}
.dl-btn{display:flex;align-items:center;gap:6px;height:34px;padding:0 14px 0 11px;border-radius:17px;font-size:13.5px;font-weight:700;color:var(--accent);border:1px solid var(--border-strong);background:rgba(234,181,142,.10)}
.prog-wrap{display:flex;align-items:center;gap:8px}
.pct{font-size:14px;font-weight:700;color:var(--accent);min-width:36px;text-align:left}
.pbar{width:96px;height:6px;border-radius:3px;background:var(--track);overflow:hidden}
.pfill{height:100%;border-radius:3px;background:linear-gradient(90deg,#C98D5E,#FFE0BC);box-shadow:0 0 8px rgba(234,181,142,.55)}
/* header / summary */
.pm-head{position:absolute;top:18px;left:22px;right:22px;display:flex;align-items:center;justify-content:space-between}
.pm-title{display:flex;align-items:center;gap:12px}
.pm-title .t1{font-size:24px;font-weight:700;line-height:1.25;color:var(--text)}
.pm-title .t2{font-size:12px;color:var(--text2);margin-top:1px}
.heads{display:flex;align-items:center;gap:8px}
.back{width:44px;height:44px;border-radius:50%;display:flex;align-items:center;justify-content:center;color:var(--text)}
.search{display:flex;align-items:center;gap:8px;height:42px;width:238px;border-radius:21px;padding:0 14px;color:var(--text3);font-size:13px}
.search svg{color:var(--text2)}
.pm-sum{position:absolute;top:82px;left:22px;right:22px;height:68px;border-radius:22px;display:flex;align-items:center;justify-content:space-between;padding:0 18px}
.sum-right{display:flex;flex-direction:column;gap:6px;min-width:330px}
.sum-line{display:flex;align-items:baseline;justify-content:space-between;font-size:13px;color:var(--text2)}
.sum-line b{font-size:16px;color:var(--text);font-weight:700}
.sum-bar{height:7px;border-radius:4px;background:var(--track);overflow:hidden;position:relative}
.sum-fill{position:absolute;right:0;top:0;bottom:0;width:14px;border-radius:4px;background:linear-gradient(90deg,#C98D5E,#FFE0BC)}
.sum-chips{display:flex;align-items:center;gap:8px}
.schip{display:flex;align-items:center;gap:6px;height:34px;padding:0 12px;border-radius:17px;font-size:12px;color:var(--text2);background:rgba(255,255,255,.035);border:1px solid var(--border);white-space:nowrap}
.schip b{color:var(--text);font-weight:700}
.schip .d{width:7px;height:7px;border-radius:50%}
/* grid */
.pm-grid{position:absolute;top:162px;left:22px;right:22px;display:grid;grid-template-columns:1fr 1fr;gap:7px 20px;direction:rtl}
.pm-foot{position:absolute;bottom:9px;left:0;right:0;text-align:center;font-size:11px;color:var(--text3)}
.pm-scroll{position:absolute;left:8px;top:166px;width:4px;height:392px;border-radius:2px;background:rgba(255,255,255,.06)}
.pm-scroll i{display:block;width:4px;height:126px;border-radius:2px;background:var(--border-strong)}
"""

def screen_provinces(theme="night"):
    cards = "".join(province_card(*p) for p in PROVINCES)
    head = f'''
  <div class="pm-head">
    <div class="pm-title">
      <div class="heads">
        <div class="back glass">{icon("arrow_right", 22, 2.0)}</div>
        <div class="back glass">{icon("home", 21, 1.9)}</div>
      </div>
      <div>
        <div class="t1">مدیریت نقشه‌های آفلاین</div>
        <div class="t2">۳۱ استان ایران · دانلود امن از مخزن گیت‌هاب</div>
      </div>
    </div>
    <div class="search glass">{icon("search", 18, 1.9)}<span>جستجوی استان…</span></div>
  </div>'''
    summary = f'''
  <div class="pm-sum glass">
    <div class="sum-right">
      <div class="sum-line"><span>فضای استفاده‌شده</span><span><b>۸۶ مگابایت</b> از ۳۲ گیگابایت</span></div>
      <div class="sum-bar"><div class="sum-fill"></div></div>
    </div>
    <div class="sum-chips">
      <div class="schip"><span class="d" style="background:#7FD9A8"></span><b>۱</b> نصب‌شده</div>
      <div class="schip"><span class="d" style="background:#EAB58E"></span><b>۱</b> در حال دانلود</div>
      <div class="schip"><span class="d" style="background:#6E6760"></span><b>۲۹</b> قابل دانلود</div>
      <div class="schip">کل بسته‌ها: <b>حدود ۱٫۲ گیگابایت</b></div>
    </div>
  </div>'''
    body = f'''
  <div class="pm-grid">{cards}</div>
  <div class="pm-scroll"><i></i></div>
  <div class="pm-foot">نمایش ۱۲ از ۳۱ استان · برای دیدن بقیه به پایین بکشید</div>'''
    return f'''<div class="screen {theme}">
  <div class="pm-bg"></div>
  <div class="vignette"></div>
  {head}
  {summary}
  {body}
</div>'''

PM_BG_CSS = """
.pm-bg{position:absolute;inset:0;background:
  radial-gradient(70% 60% at 85% 0%,rgba(234,181,142,.10),transparent 70%),
  radial-gradient(60% 55% at 8% 100%,rgba(138,106,82,.10),transparent 70%),
  linear-gradient(180deg,#0E0D0D 0%,#0A0A0B 100%);}
.pm-bg:after{content:"";position:absolute;inset:0;opacity:.35;
  background-image:radial-gradient(rgba(246,217,194,.10) 1px,transparent 1px);background-size:26px 26px;
  mask-image:linear-gradient(180deg,rgba(0,0,0,.6),transparent 75%);-webkit-mask-image:linear-gradient(180deg,rgba(0,0,0,.6),transparent 75%);}
"""

def page(body, theme="night", extra_css=""):
    return f'''<!DOCTYPE html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=1024, initial-scale=1">
<title>iran-nav preview</title>
<style>
{FONTS_CSS}
{BASE_CSS}
{extra_css}
</style>
</head>
<body>
{body}
</body>
</html>'''

# ================================================================== build & render
def build():
    os.makedirs(OUT, exist_ok=True)
    html = {
        "preview-1-freedrive-night.html": page(screen_free("night"), "night"),
        "preview-2-provinces-manager.html": page(screen_provinces("night"), "night", EXTRA_PROV_CSS + PM_BG_CSS),
        "preview-3-active-route.html": page(screen_route("night"), "night"),
        "preview-4-freedrive-day.html": page(screen_free("day"), "day"),
    }
    for name, content in html.items():
        with open(os.path.join(BASE, name), "w", encoding="utf-8") as f:
            f.write(content)
    print("HTML written")
    return list(html.keys())

def render():
    from playwright.sync_api import sync_playwright
    targets = [
        ("preview-1-freedrive-night.html", "preview-1-freedrive-night.png"),
        ("preview-2-provinces-manager.html", "preview-2-provinces-manager.png"),
        ("preview-3-active-route.html", "preview-3-active-route.png"),
        ("preview-4-freedrive-day.html", "preview-4-freedrive-day.png"),
    ]
    exe = "/workspace/tmp/chrome/chrome-headless-shell-linux64/chrome-headless-shell"
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path=exe, args=["--force-device-scale-factor=1", "--font-render-hinting=none", "--no-sandbox"])
        pg = b.new_page(viewport={"width": W, "height": H}, device_scale_factor=1)
        for src, out in targets:
            pg.goto("file://" + os.path.join(BASE, src))
            pg.evaluate("document.fonts.ready.then(()=>true)")
            pg.wait_for_timeout(400)
            pg.screenshot(path=os.path.join(OUT, out), clip={"x": 0, "y": 0, "width": W, "height": H})
            print("rendered", out)
        b.close()

if __name__ == "__main__":
    build()
    if "--no-render" not in sys.argv:
        render()
