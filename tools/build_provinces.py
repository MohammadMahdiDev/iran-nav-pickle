#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
خط تولید بسته‌های برداری آفلاین «مسیریاب آفلاین ایران» (.irnav) از فایل OSM پ.ب.ف ایران (Geofabrik).

هر بستهٔ استان شامل:
  - خیابان‌ها و معابر (با نام فارسی، کلاس راه، یک‌طرفه)
  - پارک‌ها/فضای سبز و پهنه‌های آبی
  - نام شهرها/شهرک‌ها/روستاها
  - دست‌اندازها (traffic_calming=*)
  - دوربین‌های سرعت (highway=speed_camera + maxspeed)

فرمت .irnav: GZIP + باینری با امضای IRNV (نسخهٔ ۱) — منطبق با IrnavCodec.kt در اپ اندروید.

نمونهٔ اجرا:
    python3 tools/build_provinces.py --pbf iran-latest.osm.pbf --province all --update-catalog
    python3 tools/build_provinces.py --province tehran,sample --update-catalog
"""
import argparse
import gzip
import hashlib
import json
import math
import os
import re
import struct
import sys
import time
import urllib.request

try:
    import osmium
except ImportError:
    print("خطا: کتابخانهٔ osmium نصب نیست (pip install osmium)", file=sys.stderr)
    sys.exit(2)

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA_DIR = os.path.join(ROOT, "data")
ASSETS_DIR = os.path.join(ROOT, "app", "src", "main", "assets")
SAMPLE_ID = "sample-tehran"
SAMPLE_NAME = "تهران (نمونهٔ مرکزی)"
SAMPLE_BBOX = dict(minLat=35.660, minLon=51.330, maxLat=35.780, maxLon=51.470)
MAGIC = 0x49524E56  # IRNV

HW_CLASS = {
    "motorway": 1, "motorway_link": 1, "trunk": 1, "trunk_link": 1,
    "primary": 2, "primary_link": 2,
    "secondary": 3, "secondary_link": 3, "tertiary": 3, "tertiary_link": 3,
    "residential": 4, "unclassified": 4, "living_street": 4,
    "service": 5, "pedestrian": 5,
}
HAZARD_KIND = {
    "bump": 1, "hump": 1, "table": 2, "cushion": 3, "chicane": 4,
    "rumble_strip": 5, "dip": 5, "island": 5, "mini_roundabout": 5,
}
PLACE_RANK = {"city": 1, "town": 2, "village": 3}
GREEN_LEISURE = {"park", "garden", "nature_reserve", "recreation_ground"}
GREEN_LANDUSE = {"forest", "grass", "meadow", "recreation_ground", "village_green", "cemetery", "orchard"}
GREEN_NATURAL = {"wood", "scrub", "grassland", "wetland"}
WATER_LANDUSE = {"reservoir", "basin"}


# ------------------------------------------------------------------ helpers
def pack_str(s):
    b = s.encode("utf-8")
    if len(b) > 4096:
        b = b[:4096]
        while b and (b[-1] & 0xC0) == 0x80:
            b = b[:-1]
    return struct.pack(">H", len(b)) + b


def e6(v):
    return int(round(v * 1_000_000.0))


def enc_points(pts):
    """pts: list[(lat, lon)] -> int32 count + delta-encoded E6 coords"""
    if not pts:
        return struct.pack(">i", 0)
    out = bytearray(struct.pack(">i", len(pts)))
    prev_la = prev_lo = 0
    for i, (lat, lon) in enumerate(pts):
        la = e6(lat)
        lo = e6(lon)
        if i == 0:
            out += struct.pack(">ii", la, lo)
        else:
            out += struct.pack(">ii", la - prev_la, lo - prev_lo)
        prev_la, prev_lo = la, lo
    return bytes(out)


def simplify(pts, tol_deg=0.000016):
    """داگلاس-پوکر روی مختصات درجه؛ تحمل ~۱٫۵ متر"""
    if len(pts) <= 2:
        return pts
    lat0 = sum(p[0] for p in pts) / len(pts)
    kx = 111320.0 * math.cos(math.radians(lat0))
    ky = 110540.0
    xy = [((p[1]) * kx, (p[0]) * ky) for p in pts]
    tol = tol_deg * 111000.0

    def perp(i, a, b):
        ax, ay = xy[a]
        bx, by = xy[b]
        px, py = xy[i]
        dx, dy = bx - ax, by - ay
        if dx == 0 and dy == 0:
            return math.hypot(px - ax, py - ay)
        t = ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)
        t = max(0.0, min(1.0, t))
        return math.hypot(px - (ax + t * dx), py - (ay + t * dy))

    keep = [False] * len(pts)
    keep[0] = keep[-1] = True
    stack = [(0, len(pts) - 1)]
    while stack:
        a, b = stack.pop()
        if b <= a + 1:
            continue
        maxd = -1.0
        idx = -1
        for i in range(a + 1, b):
            d = perp(i, a, b)
            if d > maxd:
                maxd = d
                idx = i
        if maxd > tol and idx > 0:
            keep[idx] = True
            stack.append((a, idx))
            stack.append((idx, b))
    return [p for i, p in enumerate(pts) if keep[i]]


def dedupe_e6(pts):
    out = []
    last = None
    for lat, lon in pts:
        key = (e6(lat), e6(lon))
        if key != last:
            out.append((lat, lon))
            last = key
    return out


def parse_maxspeed(raw):
    if not raw:
        return 0
    s = str(raw).strip().lower()
    m = re.search(r"(\d+(?:\.\d+)?)", s)
    if not m:
        return 0
    val = float(m.group(1))
    if "mph" in s:
        val *= 1.60934
    kmh = int(round(val))
    if kmh < 5 or kmh > 300:
        return 0
    return kmh


class ProvinceTable:
    def __init__(self, provinces):
        self.items = []
        for p in provinces:
            b = p["bbox"]
            area = (b["maxLat"] - b["minLat"]) * (b["maxLon"] - b["minLon"])
            self.items.append((p["id"], b["minLat"], b["minLon"], b["maxLat"], b["maxLon"], area))
        self.by_id = {p["id"]: p for p in provinces}

    def assign(self, lat, lon):
        best = None
        for pid, minLa, minLo, maxLa, maxLo, area in self.items:
            margin = 0.03
            if minLa - margin <= lat <= maxLa + margin and minLo - margin <= lon <= maxLo + margin:
                if best is None or area < best[1]:
                    best = (pid, area)
        return best[0] if best else None


class Spool:
    """نویسندهٔ جریانی رکوردهای خام هر بسته (بدون هدر) — هر نوع رکورد در یک فایل موقت مجزا"""
    def __init__(self, directory, pid, name, bbox):
        self.pid = pid
        self.name = name
        self.bbox = bbox
        self.dir = directory
        os.makedirs(directory, exist_ok=True)
        self.handles = {}
        self.counts = dict(roads=0, areas=0, places=0, hazards=0, cameras=0)

    def _w(self, kind):
        h = self.handles.get(kind)
        if h is None:
            h = open(os.path.join(self.dir, self.pid + "." + kind), "wb", buffering=1024 * 256)
            self.handles[kind] = h
        return h

    def road(self, cls, oneway, name, pts):
        self._w("roads").write(struct.pack(">BB", cls, 1 if oneway else 0) + pack_str(name) + enc_points(pts))
        self.counts["roads"] += 1

    def area(self, kind, name, pts):
        self._w("areas").write(struct.pack(">B", kind) + pack_str(name) + enc_points(pts))
        self.counts["areas"] += 1

    def place(self, name, rank, lat, lon):
        self._w("places").write(pack_str(name) + struct.pack(">Bii", rank, e6(lat), e6(lon)))
        self.counts["places"] += 1

    def hazard(self, kind, label, lat, lon):
        self._w("hazards").write(struct.pack(">B", kind) + pack_str(label) + struct.pack(">ii", e6(lat), e6(lon)))
        self.counts["hazards"] += 1

    def camera(self, kind, maxspeed, name, lat, lon):
        self._w("cameras").write(struct.pack(">BH", kind, max(0, min(300, int(maxspeed)))) + pack_str(name) + struct.pack(">ii", e6(lat), e6(lon)))
        self.counts["cameras"] += 1

    def _close(self):
        for h in self.handles.values():
            try:
                h.flush(); h.close()
            except Exception:
                pass
        self.handles = {}

    def finalize(self, out_path):
        self._close()
        b = self.bbox
        os.makedirs(os.path.dirname(out_path), exist_ok=True)
        tmp = out_path + ".tmp"
        with open(tmp, "wb") as raw:
            gz = gzip.GzipFile(filename="", mode="wb", fileobj=raw, compresslevel=6, mtime=0)
            gz.write(struct.pack(">ii", MAGIC, 1))
            gz.write(pack_str(self.pid))
            gz.write(pack_str(self.name))
            gz.write(struct.pack(">dddd", b["minLat"], b["minLon"], b["maxLat"], b["maxLon"]))
            gz.write(struct.pack(">iiiii", self.counts["roads"], self.counts["areas"], self.counts["places"],
                                 self.counts["hazards"], self.counts["cameras"]))
            for kind in ("roads", "areas", "places", "hazards", "cameras"):
                path = os.path.join(self.dir, self.pid + "." + kind)
                if not os.path.exists(path):
                    continue
                with open(path, "rb") as sp:
                    while True:
                        chunk = sp.read(1 << 20)
                        if not chunk:
                            break
                        gz.write(chunk)
                os.remove(path)
            gz.close()
        os.replace(tmp, out_path)
        return self.counts


class Builder(osmium.SimpleHandler):
    def __init__(self, table, spools, sample_spool):
        super().__init__()
        self.table = table
        self.spools = spools
        self.sample = sample_spool
        self.seen = 0
        self.t0 = time.time()

    def _targets(self, lat, lon):
        t = []
        if self.sample is not None:
            b = SAMPLE_BBOX
            if b["minLat"] <= lat <= b["maxLat"] and b["minLon"] <= lon <= b["maxLon"]:
                t.append(self.sample)
        pid = self.table.assign(lat, lon)
        if pid is not None and pid in self.spools:
            t.append(self.spools[pid])
        elif pid is not None and self.sample is not None and pid == "tehran":
            # در ساخت فقط نمونه، ممکن است استان تهران در لیست هدف نباشد
            pass
        return t

    def node(self, n):
        tags = n.tags
        if not tags:
            return
        lat = n.location.lat
        lon = n.location.lon
        if not lat or not lon:
            return
        interesting = False
        place = tags.get("place")
        tc = tags.get("traffic_calming")
        is_cam = tags.get("highway") == "speed_camera"
        if place in PLACE_RANK or (tc and tc != "no") or is_cam:
            interesting = True
        if not interesting:
            return
        targets = self._targets(lat, lon)
        if not targets:
            return
        if place in PLACE_RANK:
            name = tags.get("name") or tags.get("name:fa") or ""
            if name:
                for sp in targets:
                    sp.place(name, PLACE_RANK[place], lat, lon)
        if tc and tc != "no":
            kind = HAZARD_KIND.get(tc, 5)
            label = tags.get("name") or ""
            for sp in targets:
                sp.hazard(kind, label, lat, lon)
        if is_cam:
            kind = 2 if (tags.get("enforcement") == "average" or tags.get("camera:type") == "average") else 1
            ms = parse_maxspeed(tags.get("maxspeed")) or parse_maxspeed(tags.get("maxspeed:forward"))
            name = tags.get("name") or tags.get("ref") or ""
            for sp in targets:
                sp.camera(kind, ms, name, lat, lon)

    def way(self, w):
        tags = w.tags
        if not tags:
            return
        hw = tags.get("highway")
        is_road = hw in HW_CLASS
        # پهنهٔ سبز/آب
        area_kind = None
        if tags.get("natural") in ("water",) or tags.get("waterway") == "riverbank" or tags.get("landuse") in WATER_LANDUSE:
            area_kind = 2
        elif (tags.get("leisure") in GREEN_LEISURE or tags.get("landuse") in GREEN_LANDUSE
              or tags.get("natural") in GREEN_NATURAL):
            area_kind = 1
        if not is_road and area_kind is None:
            return
        if is_road:
            if tags.get("access") in ("private", "no") and tags.get("highway") == "service":
                return
            if tags.get("service") in ("parking_aisle", "driveway", "emergency_access"):
                return
        try:
            nodes = w.nodes
            if len(nodes) < 2:
                return
            pts = [(nd.location.lat, nd.location.lon) for nd in nodes if nd.location.valid()]
        except Exception:
            return
        if len(pts) < 2:
            return
        closed = area_kind is not None and len(pts) >= 4 and abs(pts[0][0] - pts[-1][0]) < 1e-7 and abs(pts[0][1] - pts[-1][1]) < 1e-7
        if area_kind is not None and not closed:
            area_kind = None
        if not is_road and area_kind is None:
            return
        clat = sum(p[0] for p in pts) / len(pts)
        clon = sum(p[1] for p in pts) / len(pts)
        targets = self._targets(clat, clon)
        if not targets:
            return
        if is_road:
            cls = HW_CLASS[hw]
            oneway = str(tags.get("oneway", "")).lower() in ("yes", "true", "1", "-1") or tags.get("junction") == "roundabout"
            name = tags.get("name") or tags.get("name:fa") or tags.get("ref") or ""
            if len(name) > 120:
                name = name[:120]
            simp = simplify(pts)
            simp = dedupe_e6(simp)
            if len(simp) < 2:
                return
            if len(simp) > 2500:
                simp = simp[:: max(1, len(simp) // 2500)]
            for sp in targets:
                sp.road(cls, oneway, name, simp)
        if area_kind is not None:
            name = tags.get("name") or ""
            if len(name) > 120:
                name = name[:120]
            simp = simplify(pts, tol_deg=0.000035)
            simp = dedupe_e6(simp)
            if len(simp) < 4:
                return
            if simp[0] != simp[-1]:
                simp.append(simp[0])
            if len(simp) > 1200:
                step = max(1, len(simp) // 1200)
                simp = simp[::step] + [simp[-1]]
            for sp in targets:
                sp.area(area_kind, name, simp)


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        while True:
            chunk = f.read(1 << 20)
            if not chunk:
                break
            h.update(chunk)
    return h.hexdigest()


def download_pbf(dest):
    url = "https://download.geofabrik.de/asia/iran/iran-latest.osm.pbf"
    print("دریافت فایل OSM ایران از Geofabrik ...")
    req = urllib.request.Request(url, headers={"User-Agent": "IranNavMapBuilder/1.0 (offline map pipeline)"})
    with urllib.request.urlopen(req) as r, open(dest + ".part", "wb") as f:
        while True:
            chunk = r.read(1 << 20)
            if not chunk:
                break
            f.write(chunk)
    os.replace(dest + ".part", dest)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--pbf", default=os.path.join(ROOT, "iran-latest.osm.pbf"))
    ap.add_argument("--out", default=os.path.join(ROOT, "packages"))
    ap.add_argument("--province", default="all", help="all یا شناسه‌های جداشده با ویرگول؛ sample برای نمونه")
    ap.add_argument("--update-catalog", action="store_true")
    ap.add_argument("--release-base", default="https://github.com/MohammadMahdiDev/iran-nav-pickle/releases/download/provinces-v1")
    ap.add_argument("--download", action="store_true")
    ap.add_argument("--sample-always", action="store_true", default=True)
    args = ap.parse_args()

    if not os.path.isfile(args.pbf):
        if args.download:
            download_pbf(args.pbf)
        else:
            print(f"فایل PBF پیدا نشد: {args.pbf} (با --download دریافت کنید)", file=sys.stderr)
            sys.exit(2)

    with open(os.path.join(DATA_DIR, "provinces.json"), encoding="utf-8") as f:
        catalog = json.load(f)
    provinces = catalog["provinces"]

    sel = args.province.strip()
    if sel == "all":
        target_ids = [p["id"] for p in provinces]
        build_sample = True
    else:
        target_ids = [x.strip() for x in sel.split(",") if x.strip()]
    build_sample = (sel == "all") or (SAMPLE_ID in target_ids)
    target_ids = [x for x in target_ids if x != SAMPLE_ID]

    work = os.path.join(args.out, ".work")
    os.makedirs(work, exist_ok=True)
    table = ProvinceTable(provinces)
    spools = {}
    for p in provinces:
        if p["id"] in target_ids:
            spools[p["id"]] = Spool(work, p["id"], p["nameFa"], p["bbox"])
    sample_spool = Spool(work, SAMPLE_ID, SAMPLE_NAME, SAMPLE_BBOX) if build_sample else None
    # اگر فقط نمونه ساخته می‌شود، هنوز باید hw/place داخل تهران به sample برسد
    print(f"پردازش {args.pbf} → استان‌ها: {', '.join(target_ids) if target_ids else '—'}" + (" + نمونه" if build_sample else ""))
    handler = Builder(table, spools, sample_spool)
    handler.apply_file(args.pbf, locations=True, idx="flex_mem")
    print("پردازش PBF تمام شد.")

    built = {}
    for pid, sp in spools.items():
        out_path = os.path.join(args.out, pid + ".irnav")
        counts = sp.finalize(out_path)
        size = os.path.getsize(out_path)
        sha = sha256_file(out_path)
        built[pid] = dict(size=size, sha=sha, counts=counts)
        print(f"  {pid}: {size/1048576:.2f} MB · {counts}")

    if sample_spool is not None:
        sample_out = os.path.join(args.out, "sample-tehran.irnav")
        counts = sample_spool.finalize(sample_out)
        print(f"  {SAMPLE_ID}: {os.path.getsize(sample_out)/1048576:.2f} MB · {counts}")
        if args.update_catalog:
            os.makedirs(ASSETS_DIR, exist_ok=True)
            with open(sample_out, "rb") as src, open(os.path.join(ASSETS_DIR, "sample-tehran.irnav"), "wb") as dst:
                dst.write(src.read())

    if args.update_catalog:
        now = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())
        catalog["generatedAt"] = now
        catalog["releaseBaseUrl"] = args.release_base.rstrip("/")
        for p in provinces:
            pid = p["id"]
            if pid in built:
                b = built[pid]
                p["sizeBytes"] = b["size"]
                p["sha256"] = b["sha"]
                p["features"] = b["counts"]
                p["roadCount"] = b["counts"]["roads"]
                p["hazardCount"] = b["counts"]["hazards"]
                p["cameraCount"] = b["counts"]["cameras"]
            p["fileName"] = pid + ".irnav"
            p["url"] = args.release_base.rstrip("/") + "/" + p["fileName"]
        with open(os.path.join(DATA_DIR, "provinces.json"), "w", encoding="utf-8") as f:
            json.dump(catalog, f, ensure_ascii=False, indent=2)
            f.write("\n")
        manifest = dict(version=1, updatedAt=now, baseUrl=args.release_base.rstrip("/"), provinces=provinces)
        with open(os.path.join(DATA_DIR, "manifest.json"), "w", encoding="utf-8") as f:
            json.dump(manifest, f, ensure_ascii=False, indent=2)
            f.write("\n")
        os.makedirs(ASSETS_DIR, exist_ok=True)
        for name in ("provinces.json", "manifest.json"):
            with open(os.path.join(DATA_DIR, name), encoding="utf-8") as src, open(os.path.join(ASSETS_DIR, name), "w", encoding="utf-8") as dst:
                dst.write(src.read())
        print("کاتالوگ data/provinces.json و data/manifest.json به‌روز شد.")


if __name__ == "__main__":
    main()
