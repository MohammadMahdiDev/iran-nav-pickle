#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
خط تولید کاشی‌های برداری واقعی MBTiles (فرمت استاندارد Mapbox Vector Tile v2 در SQLite)
از فایل PBF اوپن‌استریت‌مپ — برای موتور MapLibre Native.

خروجی: یک فایل .mbtiles که مستقیماً با `mbtiles:///.../file.mbtiles` در MapLibre بارگذاری می‌شود.

لایه‌ها:
  - landuse   (پهنه‌های شهری: residential / commercial / retail / industrial / education / hospital / ...)
  - park      (پارک، باغ، چمن، جنگل، زمین ورزشی، گورستان)
  - water     (پهنهٔ آبی)  ·  waterway (رود/جوی/کانال)
  - building  (ردپای ساختمان + render_height / render_min_height برای fill-extrusion)
  - road      (شبکهٔ راه: motorway / trunk / primary / secondary / tertiary / residential / living / service / pedestrian / track / path)
  - rail      (ریل شهری/بین‌شهری)
  - place     (نام محله/شهر: city/town/village/suburb/quarter/neighbourhood)
  - poi       (نقاط شاخص: fuel / hospital / pharmacy / mosque / restaurant / cafe / school / university / bank / supermarket / metro / bus / park / ...)
  - traffic_calming (دست‌انداز: bump / table / cushion / chicane / other)
  - speed_camera    (دوربین سرعت + maxspeed)

اجرا:
    python3 tools/build_mbtiles.py --pbf iran-latest.osm.pbf \
        --bbox 51.32,35.68,51.48,35.77 --out app/src/main/assets/maps/tehran-sample.mbtiles \
        --minzoom 10 --maxzoom 16 --name "تهران — مرکز و شرق"
"""
import argparse
import gzip
import io
import json
import math
import os
import sqlite3
import struct
import sys
import time

import osmium
from shapely.geometry import Point, LineString, Polygon, MultiPolygon, MultiLineString, box as sbox
from shapely.ops import transform as shp_transform

# ---------------------------------------------------------------- helpers

def parse_num(v):
    if v is None:
        return None
    # v3.5: «50 km/h»، «60 mph»، «12 m»، «۱۲ متر» (قبلاً m حذف و km/h به None می‌رسید)
    import re
    s = str(v).strip().lower().split(";")[0].replace(",", ".")
    s = s.translate(str.maketrans("۰۱۲۳۴۵۶۷۸۹", "0123456789"))
    m = re.match(r"\s*([0-9]+(?:\.[0-9]+)?)", s)
    if not m:
        return None
    x = float(m.group(1))
    return x * 1.609 if "mph" in s else x


def parse_len(v):
    v = parse_num(v)
    if v is None:
        return None
    return v


def tags_dict(o):
    d = {}
    for tg in o.tags:
        d[tg.k] = tg.v
    return d


def localized_name(t):
    return t.get("name:fa") or t.get("name") or t.get("int_name") or t.get("name:en")


def tag_val(t, *keys, default=None):
    for k in keys:
        if k in t:
            return t[k]
    return default


def merc(lon, lat):
    x = (lon + 180.0) / 360.0
    s = math.sin(math.radians(lat))
    if s > 0.9999999:
        s = 0.9999999
    if s < -0.9999999:
        s = -0.9999999
    y = 0.5 - math.log((1 + s) / (1 - s)) / (4 * math.pi)
    return x, y


def ring_area_m2(coords):
    """مساحت تقریبی چندضلعی (لیست (lon,lat)) بر حسب متر مربع."""
    if len(coords) < 3:
        return 0.0
    lat0 = sum(p[1] for p in coords) / len(coords)
    kx = 111320.0 * math.cos(math.radians(lat0))
    ky = 110540.0
    a = 0.0
    for i in range(len(coords)):
        x1, y1 = coords[i]
        x2, y2 = coords[(i + 1) % len(coords)]
        a += (x1 * kx) * (y2 * ky) - (x2 * kx) * (y1 * ky)
    return abs(a) * 0.5


# ---------------------------------------------------------------- classification

ROAD_CLASS = {
    "motorway": "motorway", "motorway_link": "motorway",
    "trunk": "trunk", "trunk_link": "trunk",
    "primary": "primary", "primary_link": "primary",
    "secondary": "secondary", "secondary_link": "secondary",
    "tertiary": "tertiary", "tertiary_link": "tertiary",
    "residential": "residential", "unclassified": "residential", "road": "residential",
    "living_street": "living", "pedestrian": "pedestrian",
    "service": "service",
    "track": "track", "footway": "path", "path": "path", "steps": "path",
    "cycleway": "path", "bridleway": "path",
}
ROAD_MINZOOM = {
    "motorway": 8, "trunk": 8, "primary": 9, "secondary": 10, "tertiary": 12,
    "residential": 13, "living": 14, "pedestrian": 14, "service": 14,
    "track": 15, "path": 15,
}
ROAD_SKIP = {"construction", "proposed", "abandoned", "disused", "razed", "platform", "bus_stop",
             "elevator", "corridor", "raceway", "busway", "rest_area", "services"}

LU_CLASS = {
    "residential": "residential", "commercial": "commercial", "retail": "retail",
    "industrial": "industrial", "railway": "industrial", "military": "military",
    "construction": "construction", "brownfield": "construction", "landfill": "construction",
    "cemetery": "cemetery", "education": "education", "institutional": "institutional",
    "religious": "religious", "farmland": "farmland", "farmyard": "farmland",
    "orchard": "green", "forest": "forest", "grass": "grass", "meadow": "grass",
    "recreation_ground": "park", "village_green": "park", "plant_nursery": "green",
    "quarry": "industrial", "allotments": "green", "greenfield": "grass",
    "reservoir": "water", "basin": "water",
}
PARK_LEISURE = {
    "park": "park", "garden": "park", "nature_reserve": "park", "recreation_ground": "park",
    "greenfield": "park", "pitch": "pitch", "playground": "pitch", "sports_centre": "pitch",
    "stadium": "pitch", "golf_course": "golf",
}
PARK_NATURAL = {"wood": "forest", "scrub": "grass", "grassland": "grass", "wetland": "wetland", "heath": "grass"}
WATER_NATURAL = {"water", "bay", "strait", "lake"}
AMENITY_AREA = {
    "school": "education", "university": "education", "college": "education",
    "kindergarten": "education", "hospital": "hospital", "clinic": "hospital",
}

POI_KEYS = [
    ("amenity", {
        "restaurant": "restaurant", "fast_food": "restaurant", "food_court": "restaurant",
        "cafe": "cafe", "fuel": "fuel", "pharmacy": "pharmacy",
        "hospital": "hospital", "clinic": "hospital", "doctors": "hospital", "dentist": "hospital",
        "school": "school", "university": "university", "college": "university", "kindergarten": "school",
        "mosque": "mosque", "place_of_worship": "mosque",
        "bank": "bank", "atm": "bank",
        "bus_station": "bus", "taxi": "taxi",
        "marketplace": "supermarket", "library": "library", "cinema": "cinema",
        "police": "police", "fire_station": "fire_station", "post_office": "post",
        "townhall": "government", "courthouse": "government",
    }),
    ("shop", {
        "supermarket": "supermarket", "department_store": "supermarket", "mall": "supermarket",
        "bakery": "bakery", "convenience": "shop", "greengrocer": "shop",
        "butcher": "shop", "clothes": "shop", "mobile_phone": "shop", "electronics": "shop",
        "car": "shop", "car_repair": "shop", "hardware": "shop", "florist": "shop",
        "books": "shop", "shoes": "shop", "jewelry": "shop", "furniture": "shop",
        "hairdresser": "shop", "laundry": "shop", "optician": "shop", "medical_supply": "shop",
        "stationery": "shop", "tea": "shop", "nuts": "shop", "sports": "shop", "toys": "shop",
    }),
    ("tourism", {"hotel": "hotel", "motel": "hotel", "apartment": "hotel", "hostel": "hotel",
                 "attraction": "attraction", "museum": "museum", "guest_house": "hotel"}),
    ("railway", {"station": "metro", "halt": "metro", "subway_entrance": "metro", "tram_stop": "metro"}),
    ("leisure", {"fitness_centre": "sport", "sports_centre": "sport", "swimming_pool": "sport",
                 "stadium": "sport"}),
    ("healthcare", {"hospital": "hospital", "clinic": "hospital", "doctor": "hospital",
                    "dentist": "hospital", "pharmacy": "pharmacy"}),
]
POI_MINZOOM = {"fuel": 15, "hospital": 15, "metro": 15, "park": 14, "school": 15, "university": 15,
               "mosque": 15, "supermarket": 15}

HAZARD_KIND = {
    "bump": "bump", "hump": "bump", "table": "table", "cushion": "cushion",
    "chicane": "chicane", "rumble_strip": "other", "dip": "other", "island": "other",
    "mini_roundabout": "other",
}

PLACE_KIND = {
    "city": ("city", 7), "town": ("town", 9), "village": ("village", 11),
    "suburb": ("suburb", 11), "quarter": ("quarter", 13), "neighbourhood": ("neighbourhood", 13),
    "city_block": ("neighbourhood", 15), "hamlet": ("hamlet", 13),
    "isolated_dwelling": ("hamlet", 14), "borough": ("suburb", 10),
}

RAIL_CLASS = {"rail": "rail", "narrow_gauge": "rail", "subway": "transit", "light_rail": "transit",
              "tram": "transit", "monorail": "transit", "funicular": "transit"}


# ---------------------------------------------------------------- feature store


def stitch_rings(ways):
    """چسباندن لیست راه‌ها (لیست مختصات) به حلقه‌های بسته."""
    pool = [list(w) for w in ways if len(w) >= 2]
    rings = []
    while pool:
        cur = pool.pop(0)
        changed = True
        while changed and cur[0] != cur[-1]:
            changed = False
            for i, w in enumerate(pool):
                if w[0] == cur[-1]:
                    cur = cur + w[1:]
                    pool.pop(i)
                    changed = True
                    break
                if w[-1] == cur[-1]:
                    cur = cur + w[::-1][1:]
                    pool.pop(i)
                    changed = True
                    break
                if w[-1] == cur[0]:
                    cur = w + cur[1:]
                    pool.pop(i)
                    changed = True
                    break
                if w[0] == cur[0]:
                    cur = w[::-1] + cur[1:]
                    pool.pop(i)
                    changed = True
                    break
        if len(cur) >= 4 and cur[0] == cur[-1]:
            rings.append(cur)
    return rings


def _point_in_ring(pt, ring):
    x, y = pt[0], pt[1]
    inside = False
    n = len(ring)
    j = n - 1
    for i in range(n):
        xi, yi = ring[i][0], ring[i][1]
        xj, yj = ring[j][0], ring[j][1]
        if ((yi > y) != (yj > y)) and (x < (xj - xi) * (y - yi) / (yj - yi + 1e-15) + xi):
            inside = not inside
        j = i
    return inside


class Feature:
    __slots__ = ("layer", "gtype", "geom", "props", "minzoom", "zmax", "bbox")

    def __init__(self, layer, gtype, geom, props, minzoom, zmax=99):
        self.layer = layer
        self.gtype = gtype  # 1 point, 2 line, 3 polygon
        self.geom = geom    # shapely geometry in mercator unit coords
        self.props = props
        self.minzoom = minzoom
        self.zmax = zmax
        self.bbox = geom.bounds


class Extractor(osmium.SimpleHandler):
    def __init__(self, bbox, minzoom, maxzoom):
        super().__init__()
        min_lon, min_lat, max_lon, max_lat = bbox
        self.min_lon, self.min_lat, self.max_lon, self.max_lat = bbox
        pad = 0.03
        self.pl = min_lon - pad
        self.pr = max_lon + pad
        self.pb = min_lat - pad
        self.pt = max_lat + pad
        self.minzoom = minzoom
        self.maxzoom = maxzoom
        self.nodes = {}       # id -> (lon, lat) ints 1e7
        self.way_cache = {}   # id -> (coords list, tags) for multipolygon assembly
        self.features = []
        self.stats = {}

    # ------------------------------------------------------------ helpers
    def _inside(self, lon, lat):
        return self.min_lon <= lon <= self.max_lon and self.min_lat <= lat <= self.max_lat

    def _padded_inside(self, lon, lat):
        return self.pl <= lon <= self.pr and self.pb <= lat <= self.pt

    def _add_point(self, layer, lon, lat, props, minzoom):
        if minzoom > self.maxzoom:
            return
        x, y = merc(lon, lat)
        self.features.append(Feature(layer, 1, Point(x, y), props, max(minzoom, self.minzoom)))
        self._count(layer)

    def _add_line(self, layer, coords, props, minzoom):
        if len(coords) < 2 or minzoom > self.maxzoom:
            return
        try:
            xy = [merc(lon, lat) for lon, lat in coords]
            g = LineString(xy)
        except Exception:
            return
        if g.length <= 0:
            return
        self.features.append(Feature(layer, 2, g, props, max(minzoom, self.minzoom)))
        self._count(layer)

    def _add_poly(self, layer, rings, props, minzoom):
        """rings: [outer coords list, hole1 coords list, ...]"""
        if minzoom > self.maxzoom or not rings or len(rings[0]) < 3:
            return
        try:
            outer = [merc(lon, lat) for lon, lat in rings[0]]
            poly = Polygon(outer)
            if len(rings) > 1:
                holes = []
                for r in rings[1:]:
                    if len(r) >= 3:
                        holes.append([merc(lon, lat) for lon, lat in r])
                if holes:
                    poly = Polygon(outer, holes)
            if not poly.is_valid:
                poly = poly.buffer(0)
            if poly.is_empty:
                return
        except Exception:
            return
        self.features.append(Feature(layer, 3, poly, props, max(minzoom, self.minzoom)))
        self._count(layer)

    def _count(self, layer):
        self.stats[layer] = self.stats.get(layer, 0) + 1

    # ------------------------------------------------------------ node
    def node(self, o):
        l = o.location
        if not l.valid():
            return
        lon = l.lon
        lat = l.lat
        if not self._padded_inside(lon, lat):
            return
        self.nodes[o.id] = (int(round(lon * 1e7)), int(round(lat * 1e7)))
        if not self._inside(lon, lat):
            return
        t = tags_dict(o)
        if not t:
            return

        tc = t.get("traffic_calming")
        if tc and tc != "no":
            kind = HAZARD_KIND.get(tc, "other")
            self._add_point("traffic_calming", lon, lat, {"kind": kind}, 15)
            return

        if t.get("highway") == "speed_camera" or t.get("enforcement") == "speed_camera":
            ms = parse_num(t.get("maxspeed"))
            props = {"kind": "camera"}
            if ms and 5 <= ms <= 200:
                props["maxspeed"] = int(ms)
            self._add_point("speed_camera", lon, lat, props, 14)
            return

        place = t.get("place")
        if place in PLACE_KIND and localized_name(t):
            cls, mz = PLACE_KIND[place]
            self._add_point("place", lon, lat, {"class": cls, "name": localized_name(t)}, mz)
            return

        poi = classify_poi(t)
        if poi is not None:
            name = localized_name(t)
            if name:
                self._add_point("poi", lon, lat, {"class": poi, "name": name},
                                POI_MINZOOM.get(poi, 16))
                return
        hn = t.get("addr:housenumber")
        if hn:   # v3.3: پلاک‌های نقطه‌ای
            self._add_point("housenumber", lon, lat, {"n": hn[:10]}, 16)

    # ------------------------------------------------------------ way
    def way(self, o):
        hw = o.tags.get("highway")
        rw = o.tags.get("railway")
        ww = o.tags.get("waterway")
        bld = o.tags.get("building")
        lu = o.tags.get("landuse")
        le = o.tags.get("leisure")
        nat = o.tags.get("natural")
        amen = o.tags.get("amenity")
        tou = o.tags.get("tourism")
        area_flag = o.tags.get("area")
        ntags = len(o.tags)
        relevant = (
            (hw is not None and hw not in ROAD_SKIP)
            or (rw in RAIL_CLASS)
            or (ww in ("river", "canal", "stream", "drain"))
            or (bld not in (None, "no"))
            or (lu is not None)
            or (le in PARK_LEISURE)
            or (nat in PARK_NATURAL or nat in WATER_NATURAL)
            or (amen in AMENITY_AREA)
            or (tou in ("attraction", "museum"))
            or (ww == "riverbank")
        )
        untagged = ntags == 0
        if not relevant and not untagged:
            return
        try:
            nids = [n.ref for n in o.nodes]
        except Exception:
            return
        if len(nids) < 2:
            return
        if untagged:
            mid = nids[len(nids) // 2]
            if self.nodes.get(nids[0]) is None and self.nodes.get(mid) is None and self.nodes.get(nids[-1]) is None:
                return
        coords = []
        for nid in nids:
            p = self.nodes.get(nid)
            if p is not None:
                coords.append((p[0] / 1e7, p[1] / 1e7))
        if len(coords) < 2:
            return
        if not any(self._inside(lon, lat) for lon, lat in coords):
            return

        if untagged:
            if len(coords) <= 400:
                self.way_cache[o.id] = coords
            return

        t = tags_dict(o)
        if hw is not None and hw not in ROAD_SKIP:
            cls = ROAD_CLASS.get(hw)
            if cls:
                props = {"class": cls}
                name = localized_name(t)
                if name:
                    props["name"] = name
                if hw.endswith("_link"):
                    props["ramp"] = 1
                if t.get("bridge") not in (None, "no"):
                    props["bridge"] = 1
                if t.get("tunnel") not in (None, "no"):
                    props["tunnel"] = 1
                if t.get("oneway") in ("yes", "1", "true"):
                    props["oneway"] = 1
                elif t.get("oneway") == "-1":
                    props["oneway"] = -1
                ref = t.get("ref")
                if ref:
                    props["ref"] = ref
                ms = parse_num(t.get("maxspeed"))
                if ms and 5 <= ms <= 250:
                    props["maxspeed"] = int(ms)
                if t.get("junction") == "roundabout":
                    props["roundabout"] = 1
                self._add_line("road", coords, props, ROAD_MINZOOM[cls])
            return

        if rw in RAIL_CLASS and t.get("service") not in ("siding", "yard", "spur"):
            self._add_line("rail", coords, {"class": RAIL_CLASS[rw]}, 10 if RAIL_CLASS[rw] == "rail" else 12)
            return

        if ww in ("river", "canal", "stream", "drain"):
            cls = "river" if ww in ("river", "canal") else "stream"
            name = localized_name(t)
            props = {"class": cls}
            if name:
                props["name"] = name
            self._add_line("waterway", coords, props, 10 if cls == "river" else 14)
            return

        if nat == "coastline":
            return

        closed = coords[0] == coords[-1]
        if closed and len(coords) >= 4 and area_flag != "no":
            self._add_area_polygon(coords, t)
        elif len(coords) <= 400:
            self.way_cache[o.id] = coords

    # ------------------------------------------------------------ relation (multipolygon)
    def relation(self, o):
        if o.tags.get("type") != "multipolygon":
            return
        t = tags_dict(o)
        relevant = (
            t.get("building") not in (None, "no") or t.get("landuse") is not None
            or t.get("leisure") in PARK_LEISURE or t.get("natural") in PARK_NATURAL
            or t.get("natural") in WATER_NATURAL or t.get("waterway") == "riverbank"
            or t.get("amenity") in AMENITY_AREA or t.get("tourism") in ("attraction", "museum")
        )
        if not relevant:
            return
        outers = []
        inners = []
        for m in o.members:
            if m.type != "w":
                continue
            c = self.way_cache.get(m.ref)
            if not c:
                continue
            (inners if m.role == "inner" else outers).append(c)
        if not outers:
            return
        outer_rings = stitch_rings(outers)
        inner_rings = stitch_rings(inners)
        for outer in outer_rings:
            if len(outer) < 4:
                continue
            holes = []
            for hole in inner_rings:
                if len(hole) >= 4 and _point_in_ring(hole[0], outer):
                    holes.append(hole)
            self._add_area_polygon(outer, t, holes)

    # ------------------------------------------------------------ polygon classification
    def _add_area_polygon(self, outer, t, holes=None):
        # outer: coords list (closed); holes: اختیاری لیست حلقه‌های داخلی
        if len(outer) < 4:
            return
        lat = outer[0][1]
        lon = outer[0][0]
        if not self._inside(lon, lat):
            # ممکن است مرکز بیرون باشد اما بخشی داخل؛ bbox را چک کن
            lons = [p[0] for p in outer]
            lats = [p[1] for p in outer]
            if max(lons) < self.min_lon or min(lons) > self.max_lon or max(lats) < self.min_lat or min(lats) > self.max_lat:
                return
        area = ring_area_m2(outer)

        b = t.get("building")
        if b and b != "no":
            if area < 12:
                return
            h = parse_len(t.get("height"))
            lv = parse_num(t.get("building:levels"))
            if h is None:
                if lv and 0 < lv < 80:
                    h = lv * 3.2
                else:
                    # ارتفاع پیش‌فرض واقع‌گرایانه (OSM بدون برچسب ارتفاع) + تنوع کوچک ثابت
                    h = 3.6 + ((sum(ord(c) for c in (t.get("name", "") + str(round(lon, 4)))) % 4) * 0.7)
            h = max(2.5, min(h, 160.0))
            mh = parse_len(t.get("min_height"))
            ml = parse_num(t.get("building:min_level"))
            if mh is None and ml and ml > 0:
                mh = ml * 3.2
            if mh is None or mh >= h:
                mh = 0.0
            props = {"render_height": int(round(h)), "render_min_height": int(round(mh))}
            self._add_poly("building", [outer] + (holes or []), props, 15)
            hn = t.get("addr:housenumber")
            if hn:   # v3.3: پلاک روی ساختمان (z16+)
                self._add_area_label(outer, "housenumber", {"n": hn[:10]}, 16)
            poi = classify_poi(t)
            if poi is not None:
                nm = localized_name(t)
                if nm:
                    self._add_area_label(outer, "poi", {"class": poi, "name": nm}, POI_MINZOOM.get(poi, 16))
            return

        nat = t.get("natural")
        if nat in WATER_NATURAL or t.get("waterway") == "riverbank" or t.get("landuse") in ("reservoir", "basin"):
            mz = 8 if area > 1_000_000 else (10 if area > 50000 else 12)
            self._add_poly("water", [outer] + (holes or []), {"class": "water"}, mz)
            return

        le = t.get("leisure")
        if le in PARK_LEISURE:
            cls = PARK_LEISURE[le]
            mz = 9 if area > 1_000_000 else (11 if area > 60000 else (13 if area > 4000 else (16 if cls == "pitch" else 15)))
            self._add_poly("park", [outer] + (holes or []), {"class": cls}, mz)
            name = localized_name(t)
            if name and area > 5000:
                self._add_area_label(outer, "poi", {"class": "park", "name": name}, 14)
            return

        if nat in PARK_NATURAL:
            mz = 9 if area > 1_000_000 else (11 if area > 60000 else (13 if area > 4000 else 15))
            self._add_poly("park", [outer] + (holes or []), {"class": PARK_NATURAL[nat]}, mz)
            return

        amen = t.get("amenity")
        if amen in AMENITY_AREA:
            cls = AMENITY_AREA[amen]
            mz = 13 if area > 15000 else 14
            self._add_poly("landuse", [outer] + (holes or []), {"class": cls}, mz)
            name = localized_name(t)
            if name and area > 800:
                self._add_area_label(outer, "poi", {"class": "hospital" if cls == "hospital" else "school", "name": name}, 15)
            return

        lu = t.get("landuse")
        if lu in LU_CLASS:
            cls = LU_CLASS[lu]
            if cls == "water":
                self._add_poly("water", [outer], {"class": "water"}, 8 if area > 1_000_000 else 10)
                return
            if cls in ("park", "green", "forest", "grass"):
                mz = 9 if area > 1_000_000 else (11 if area > 60000 else (13 if area > 4000 else 15))
                self._add_poly("park", [outer] + (holes or []), {"class": "forest" if cls == "forest" else cls}, mz)
                return
            mz = 9 if area > 1_000_000 else (11 if area > 120000 else (12 if area > 12000 else 14))
            self._add_poly("landuse", [outer] + (holes or []), {"class": cls}, mz)
            return

        # زمین‌های ورزشی/مذهبی به‌صورت POI اگر نام دارند
        if t.get("tourism") in ("attraction", "museum") and localized_name(t):
            self._add_area_label(outer, "poi", {"class": t.get("tourism") == "museum" and "museum" or "attraction",
                                                "name": localized_name(t)}, 15)

    def _add_area_label(self, ring, layer, props, minzoom):
        try:
            lat = sum(p[1] for p in ring) / len(ring)
            lon = sum(p[0] for p in ring) / len(ring)
            if self._inside(lon, lat):
                self._add_point(layer, lon, lat, props, minzoom)
        except Exception:
            pass


def classify_poi(t):
    for key, table in POI_KEYS:
        v = t.get(key)
        if v in table:
            return table[v]
    if t.get("highway") == "bus_stop":
        return None
    return None


# ---------------------------------------------------------------- MVT encoder

def enc_varint(n):
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def enc_sint(v):
    return enc_varint((v << 1) ^ (v >> 31) if v >= 0 else (((-v) << 1) - 1))


def zigzag(v):
    return (v << 1) ^ (v >> 31)


def cmd(id_, count):
    return (id_ & 0x7) | (count << 3)


def field_varint(num, val):
    return enc_varint((num << 3) | 0) + enc_varint(val)


def field_bytes(num, data):
    return enc_varint((num << 3) | 2) + enc_varint(len(data)) + data


def field_str(num, s):
    return field_bytes(num, s.encode("utf-8"))


def field_packed(num, values):
    buf = bytearray()
    for v in values:
        buf += enc_varint(v)
    return field_bytes(num, bytes(buf))


def signed_area(ring):
    a = 0
    n = len(ring)
    for i in range(n):
        x1, y1 = ring[i]
        x2, y2 = ring[(i + 1) % n]
        a += x1 * y2 - x2 * y1
    return a * 0.5


def encode_ring(ring, cursor):
    """ring: list of (x,y) int (بدون تکرار نقطهٔ آخر). برمی‌گرداند (bytes, cursor)."""
    out = bytearray()
    x0, y0 = ring[0]
    out += enc_varint(cmd(1, 1))
    out += enc_varint(zigzag(x0 - cursor[0])) + enc_varint(zigzag(y0 - cursor[1]))
    cursor[0], cursor[1] = x0, y0
    if len(ring) > 1:
        out += enc_varint(cmd(2, len(ring) - 1))
        for (x, y) in ring[1:]:
            out += enc_varint(zigzag(x - cursor[0])) + enc_varint(zigzag(y - cursor[1]))
            cursor[0], cursor[1] = x, y
    out += enc_varint(cmd(7, 1))
    return bytes(out), cursor


def geom_to_commands(gtype, geom, scale, tx, ty, simplify_tol=0.8):
    """geom در مختصات mercator واحد (0..1). خروجی: (commands bytes, count) یا None."""
    # مقیاس و جابه‌جایی به مختصات کاشی
    def xf(x, y, z=None):
        return ((x * scale - tx * 4096.0), (y * scale - ty * 4096.0))

    g = shp_transform(xf, geom)
    if simplify_tol > 0 and gtype != 1:
        g = g.simplify(simplify_tol, preserve_topology=(gtype == 3))
    if g.is_empty:
        return None

    def rnd(pts):
        out = []
        for p in pts:
            xi = int(round(p[0]))
            yi = int(round(p[1]))
            if not out or out[-1] != (xi, yi):
                out.append((xi, yi))
        return out

    cursor = [0, 0]
    body = bytearray()

    if gtype == 1:
        geoms = [g] if g.geom_type == "Point" else [q for q in getattr(g, "geoms", []) if q.geom_type == "Point"]
        pts = rnd([(q.x, q.y) for q in geoms])
        if not pts:
            return None
        body += enc_varint(cmd(1, len(pts)))
        for (x, y) in pts:
            body += enc_varint(zigzag(x - cursor[0])) + enc_varint(zigzag(y - cursor[1]))
            cursor[0], cursor[1] = x, y
        return bytes(body), 1

    if gtype == 2:
        if g.geom_type == "LineString":
            lines = [g]
        elif g.geom_type == "MultiLineString":
            lines = list(g.geoms)
        elif g.geom_type == "GeometryCollection":
            lines = [q for q in g.geoms if q.geom_type in ("LineString", "MultiLineString")]
            lines = [q for l in lines for q in (l.geoms if l.geom_type == "MultiLineString" else [l])]
        else:
            return None
        total = 0
        for ls in lines:
            pts = rnd(ls.coords)
            if len(pts) < 2:
                continue
            x0, y0 = pts[0]
            body += enc_varint(cmd(1, 1))
            body += enc_varint(zigzag(x0 - cursor[0])) + enc_varint(zigzag(y0 - cursor[1]))
            cursor[0], cursor[1] = x0, y0
            body += enc_varint(cmd(2, len(pts) - 1))
            for (x, y) in pts[1:]:
                body += enc_varint(zigzag(x - cursor[0])) + enc_varint(zigzag(y - cursor[1]))
                cursor[0], cursor[1] = x, y
            total += 1
        if total == 0:
            return None
        return bytes(body), 2

    # polygons
    if g.geom_type == "Polygon":
        polys = [g]
    elif g.geom_type == "MultiPolygon":
        polys = list(g.geoms)
    elif g.geom_type == "GeometryCollection":
        polys = []
        for q in g.geoms:
            if q.geom_type == "Polygon":
                polys.append(q)
            elif q.geom_type == "MultiPolygon":
                polys.extend(q.geoms)
    else:
        return None

    total = 0
    for poly in polys:
        rings = [poly.exterior] + list(poly.interiors)
        for idx, r in enumerate(rings):
            pts = rnd(r.coords)
            if len(pts) >= 2 and pts[0] == pts[-1]:
                pts = pts[:-1]
            if len(pts) < 3:
                continue
            if abs(signed_area(pts)) < 4.0:
                continue
            # در مختصات کاشی (y رو به پایین): حلقهٔ بیرونی باید ساعتگرد (مساحت مثبت) باشد
            a = signed_area(pts)
            want_positive = (idx == 0)
            if (a > 0) != want_positive:
                pts = pts[::-1]
            data, cursor = encode_ring(pts, cursor)
            body += data
            total += 1
    if total == 0:
        return None
    return bytes(body), 3


def encode_value(v):
    if isinstance(v, bool):
        return field_varint(7, 1 if v else 0)
    if isinstance(v, int):
        if v >= 0:
            return field_varint(5, v)
        return field_varint(6, zigzag(v) if False else (((v << 1) ^ (v >> 31)) & 0xFFFFFFFF))
    if isinstance(v, float):
        return field_varint(3, 0)[:0] + enc_varint((3 << 3) | 1) + struct.pack("<d", v)
    return field_str(1, str(v))


def encode_layer(name, feats, extent=4096):
    keys = []
    key_idx = {}
    vals = []
    val_idx = {}
    features_bytes = bytearray()
    for (fid, tags, gtype, geom, count) in feats:
        if not tags:
            tag_ints = []
        else:
            tag_ints = []
            for k, v in tags.items():
                ki = key_idx.get(k)
                if ki is None:
                    ki = len(keys)
                    key_idx[k] = ki
                    keys.append(k)
                vk = (type(v), v)
                vi = val_idx.get(vk)
                if vi is None:
                    vi = len(vals)
                    val_idx[vk] = vi
                    vals.append(v)
                tag_ints.append(ki)
                tag_ints.append(vi)
        fb = field_varint(1, fid) if fid is not None else b""
        if tag_ints:
            fb += field_packed(2, tag_ints)
        fb += field_varint(3, gtype)
        fb += field_packed(4, [])[:0] + field_bytes(4, b"")[:0]
        # geometry به صورت packed uint32: باید دستورها را دوباره به varint برگردانیم؛
        # geom اینجا همان bytes خام دستورها با varint است
        fb += field_bytes(4, geom)
        features_bytes += field_bytes(2, fb)

    lb = field_varint(15, 2) + field_str(1, name)
    for k in keys:
        lb += field_str(3, k)
    for v in vals:
        lb += field_bytes(4, encode_value(v))
    lb += field_varint(5, extent)
    lb += bytes(features_bytes)
    return lb


# ---------------------------------------------------------------- tiling

def build_tiles(features, minzoom, maxzoom, out_path, meta, clip_buffer=160):
    con = sqlite3.connect(out_path)
    cur = con.cursor()
    cur.execute("CREATE TABLE IF NOT EXISTS metadata (name TEXT, value TEXT)")
    cur.execute("CREATE TABLE IF NOT EXISTS tiles (zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, tile_data BLOB)")
    cur.execute("CREATE UNIQUE INDEX IF NOT EXISTS tile_index ON tiles (zoom_level, tile_column, tile_row)")
    cur.execute("DELETE FROM tiles")
    cur.execute("DELETE FROM metadata")

    # sort features by minzoom to reduce scanning
    feats_by_min = sorted(features, key=lambda f: f.minzoom)

    total_tiles = 0
    total_bytes = 0
    for z in range(minzoom, maxzoom + 1):
        n = 1 << z
        scale = n * 4096.0
        eps = clip_buffer / scale
        active = [f for f in feats_by_min if f.minzoom <= z <= f.zmax]
        tiles = {}  # (tx,ty) -> list of feature dicts
        for f in active:
            x0, y0, x1, y1 = f.bbox
            fx0 = x0 * n - eps * n
            fx1 = x1 * n + eps * n
            fy0 = y0 * n - eps * n
            fy1 = y1 * n + eps * n
            tx0 = int(math.floor(fx0))
            tx1 = int(math.floor(fx1))
            ty0 = int(math.floor(fy0))
            ty1 = int(math.floor(fy1))
            if tx1 - tx0 > 40 or ty1 - ty0 > 40:
                # هندسهٔ خیلی بزرگ (مثلاً یک پهنهٔ عظیم) در زوم پایین: نمونه‌برداری ساده
                pass
            for tx in range(max(0, tx0), min(n - 1, tx1) + 1):
                for ty in range(max(0, ty0), min(n - 1, ty1) + 1):
                    # برش هندسه به جعبهٔ کاشی + بافر (در مختصات mercator واحد)
                    bx0 = (tx * 4096.0 - clip_buffer) / scale
                    by0 = (ty * 4096.0 - clip_buffer) / scale
                    bx1 = ((tx + 1) * 4096.0 + clip_buffer) / scale
                    by1 = ((ty + 1) * 4096.0 + clip_buffer) / scale
                    g = f.geom
                    gx0, gy0, gx1, gy1 = f.bbox
                    if gx0 >= bx0 and gy0 >= by0 and gx1 <= bx1 and gy1 <= by1:
                        clipped = g
                    else:
                        try:
                            clipped = g.intersection(sbox(bx0, by0, bx1, by1))
                        except Exception:
                            continue
                        if clipped.is_empty:
                            continue
                    tol = (1.0 if z < 11 else 0.5) if z < 13 else (1.4 if z == 13 else (1.0 if z == 14 else 0.6))
                    res = geom_to_commands(f.gtype, clipped, scale, tx, ty, simplify_tol=tol)
                    if res is None:
                        continue
                    gbytes, gtype = res
                    tiles.setdefault((tx, ty), []).append((f, gbytes, gtype))

        for (tx, ty), entries in tiles.items():
            layers = {}
            for (f, gbytes, gtype) in entries:
                layers.setdefault(f.layer, []).append(
                    (None, f.props, gtype, gbytes, 0))
            tile_buf = bytearray()
            for lname, flist in layers.items():
                tile_buf += field_bytes(3, encode_layer(lname, flist))
            if not tile_buf:
                continue
            gz = gzip.compress(bytes(tile_buf), compresslevel=6, mtime=0)
            tms_row = (1 << z) - 1 - ty
            cur.execute("INSERT OR REPLACE INTO tiles VALUES (?,?,?,?)", (z, tx, tms_row, sqlite3.Binary(gz)))
            total_tiles += 1
            total_bytes += len(gz)
        print(f"z{z}: {len(tiles)} tiles, total so far {total_tiles}, {total_bytes/1024/1024:.1f} MB", flush=True)

    md = dict(meta)
    md.setdefault("format", "pbf")
    md.setdefault("minzoom", str(minzoom))
    md.setdefault("maxzoom", str(maxzoom))
    md.setdefault("type", "baselayer")
    md.setdefault("attribution", "© OpenStreetMap contributors (ODbL)")
    md["json"] = json.dumps({"vector_layers": meta["vector_layers"]}, ensure_ascii=False)
    md.pop("vector_layers", None)
    for k, v in md.items():
        cur.execute("INSERT INTO metadata VALUES (?,?)", (k, str(v)))
    con.commit()
    con.close()
    return total_tiles, total_bytes


# ---------------------------------------------------------------- main

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--pbf", required=True)
    ap.add_argument("--bbox", required=True, help="minLon,minLat,maxLon,maxLat")
    ap.add_argument("--out", required=True)
    ap.add_argument("--minzoom", type=int, default=10)
    ap.add_argument("--maxzoom", type=int, default=16)
    ap.add_argument("--name", default="Iran Offline Vector")
    args = ap.parse_args()
    bbox = tuple(float(x) for x in args.bbox.split(","))
    min_lon, min_lat, max_lon, max_lat = bbox
    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)

    t0 = time.time()
    ex = Extractor(bbox, args.minzoom, args.maxzoom)
    osmium.apply(args.pbf, ex)
    print(f"extracted in {time.time()-t0:.1f}s; nodes={len(ex.nodes)} features={len(ex.features)} stats={ex.stats}", flush=True)

    center_lon = (min_lon + max_lon) / 2
    center_lat = (min_lat + max_lat) / 2
    meta = {
        "name": args.name,
        "description": "کاشی‌های برداری آفلاین از دادهٔ OpenStreetMap (Geofabrik, ODbL) — ساخته‌شده با tools/build_mbtiles.py",
        "bounds": f"{min_lon},{min_lat},{max_lon},{max_lat}",
        "center": f"{center_lon},{center_lat},12",
        "vector_layers": [
            {"id": "landuse", "fields": {"class": "String"}},
            {"id": "park", "fields": {"class": "String"}},
            {"id": "water", "fields": {"class": "String"}},
            {"id": "waterway", "fields": {"class": "String", "name": "String"}},
            {"id": "building", "fields": {"render_height": "Number", "render_min_height": "Number"}},
            {"id": "road", "fields": {"class": "String", "name": "String", "oneway": "Number", "maxspeed": "Number", "bridge": "Number", "tunnel": "Number", "ramp": "Number", "ref": "String", "roundabout": "Number"}},
            {"id": "rail", "fields": {"class": "String"}},
            {"id": "place", "fields": {"class": "String", "name": "String"}},
            {"id": "poi", "fields": {"class": "String", "name": "String"}},
            {"id": "traffic_calming", "fields": {"kind": "String"}},
            {"id": "speed_camera", "fields": {"kind": "String", "maxspeed": "Number"}},
        ],
    }
    tt, tb = build_tiles(ex.features, args.minzoom, args.maxzoom, args.out, meta)
    print(f"DONE {args.out}: {tt} tiles, {tb/1024/1024:.2f} MB compressed, file {os.path.getsize(args.out)/1024/1024:.2f} MB, {time.time()-t0:.1f}s")
    with open(args.out + ".stats.json", "w", encoding="utf-8") as f:
        json.dump({"stats": ex.stats, "features": len(ex.features), "tiles": tt, "compressedBytes": tb,
                   "bbox": bbox, "minzoom": args.minzoom, "maxzoom": args.maxzoom}, f, ensure_ascii=False, indent=1)


if __name__ == "__main__":
    main()
