#!/usr/bin/env python3
"""
نمایهٔ جستجوی آفلاین (SQLite FTS4) از PBF اوپن‌استریت‌مپ برای یک استان/بازه.

جدول‌ها:
  place(id INTEGER PRIMARY KEY, name, name_fa, name_en, type, lat, lon, rank)
  place_fts (FTS4, tokenize=simple) با docid = place.id و ستون norm (متن نرمال‌شده)
نرمال‌سازی باید دقیقاً با core/PersianText.kt یکی باشد (تست در هر دو طرف).

استفاده: build_search.py --pbf small.osm.pbf --bbox minLon,minLat,maxLon,maxLat --out x.search.sqlite
"""
import argparse, os, sqlite3, sys, time
import osmium

DIAC = {chr(c) for c in list(range(0x064B, 0x0660)) + [0x0670, 0x0640]}
MAP = {"ي": "ی", "ى": "ی", "ئ": "ی", "ك": "ک", "ة": "ه", "ۀ": "ه", "أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا",
       "ؤ": "و", "،": " ", "؛": " ", "؟": " ", "«": " ", "»": " ", "\u200c": " ", "\u200d": "", "\u200f": "", "\u200e": "", "ـ": ""}
for i in range(10):
    MAP[chr(0x06F0 + i)] = str(i)
    MAP[chr(0x0660 + i)] = str(i)


def normalize(s):
    """همان الگوریتم PersianText.normalize در Kotlin."""
    out = []
    for ch in s.lower():
        if ch in DIAC:
            continue
        ch = MAP.get(ch, ch)
        if ch == "":
            continue
        if ch.isalnum() or ord(ch) > 0x7F and not ch.isspace():
            out.append(ch)
        else:
            out.append(" ")
    return " ".join("".join(out).split())


PLACE_RANK = {"city": 100, "town": 90, "suburb": 70, "borough": 70, "village": 60, "quarter": 55,
              "neighbourhood": 50, "hamlet": 30}
ROAD_RANK = {"motorway": 45, "trunk": 44, "primary": 42, "secondary": 40, "tertiary": 36,
             "residential": 25, "unclassified": 22, "living_street": 20, "pedestrian": 20, "service": 8}
POI_KEYS = ("amenity", "shop", "tourism", "leisure", "historic", "office", "healthcare", "railway", "aeroway")
POI_RANK = {"hospital": 35, "university": 35, "aerodrome": 40, "station": 34, "museum": 30, "attraction": 30,
            "park": 28, "mall": 30, "marketplace": 28, "fuel": 26, "school": 20, "mosque": 22,
            "place_of_worship": 22, "cinema": 24, "hotel": 24, "bank": 18, "pharmacy": 18, "restaurant": 16}


class H(osmium.SimpleHandler):
    def __init__(self, bbox):
        super().__init__()
        self.b = bbox
        self.rows = []
        self.seen_roads = {}

    def inside(self, lon, lat):
        b = self.b
        return b[0] <= lon <= b[2] and b[1] <= lat <= b[3]

    def _names(self, t):
        name = t.get("name") or ""
        fa = t.get("name:fa") or ""
        en = t.get("name:en") or ""
        return name, fa, en

    def _add(self, t, typ, rank, lon, lat):
        name, fa, en = self._names(t)
        if not (name or fa or en) or not self.inside(lon, lat):
            return
        self.rows.append((name or fa or en, fa, en, typ, round(lat, 6), round(lon, 6), rank))

    def node(self, o):
        t = o.tags
        if "name" not in t and "name:fa" not in t:
            return
        lon, lat = o.location.lon, o.location.lat
        p = t.get("place")
        if p in PLACE_RANK:
            self._add(t, p, PLACE_RANK[p], lon, lat)
            return
        for k in POI_KEYS:
            v = t.get(k)
            if v:
                self._add(t, v, POI_RANK.get(v, 12), lon, lat)
                return

    def way(self, o):
        t = o.tags
        if "name" not in t and "name:fa" not in t:
            return
        hw = t.get("highway")
        typ = rank = None
        if hw in ROAD_RANK:
            typ, rank = hw, ROAD_RANK[hw]
        else:
            for k in POI_KEYS:
                v = t.get(k)
                if v:
                    typ, rank = v, POI_RANK.get(v, 12)
                    break
            if typ is None and t.get("place") in PLACE_RANK:
                typ = t.get("place"); rank = PLACE_RANK[typ]
        if typ is None:
            return
        try:
            nodes = [(n.lon, n.lat) for n in o.nodes if n.location.valid()]
        except osmium.InvalidLocationError:
            return
        if not nodes:
            return
        lon, lat = nodes[len(nodes) // 2]
        if hw in ROAD_RANK:
            # یک خیابان در OSM چند way است: در هر خانهٔ ~۱.۵ کیلومتری یک رکورد کافی است
            key = (t.get("name") or t.get("name:fa"), round(lat / 0.0135), round(lon / 0.0165))
            if key in self.seen_roads:
                return
            self.seen_roads[key] = 1
        self._add(t, typ, rank, lon, lat)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--pbf", required=True)
    ap.add_argument("--bbox", required=True)
    ap.add_argument("--out", required=True)
    a = ap.parse_args()
    bbox = [float(x) for x in a.bbox.split(",")]
    t0 = time.time()
    h = H(bbox)
    h.apply_file(a.pbf, locations=True, idx="flex_mem")
    if os.path.exists(a.out):
        os.remove(a.out)
    con = sqlite3.connect(a.out)
    con.execute("PRAGMA page_size=4096")
    con.execute("CREATE TABLE place(id INTEGER PRIMARY KEY, name TEXT, name_fa TEXT, name_en TEXT, type TEXT, lat REAL, lon REAL, rank INTEGER)")
    con.execute("CREATE VIRTUAL TABLE place_fts USING fts4(norm, tokenize=simple)")
    con.execute("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
    # تکراری‌ها (نام+نوع+مختصات نزدیک) حذف
    uniq = {}
    for r in h.rows:
        k = (r[0], r[3], round(r[4], 3), round(r[5], 3))
        uniq.setdefault(k, r)
    rows = sorted(uniq.values(), key=lambda r: -r[6])
    for i, r in enumerate(rows, 1):
        con.execute("INSERT INTO place VALUES (?,?,?,?,?,?,?,?)", (i,) + r)
        norm = " ".join(dict.fromkeys(normalize(x) for x in (r[0], r[1], r[2]) if x))
        con.execute("INSERT INTO place_fts(docid, norm) VALUES (?,?)", (i, norm))
    con.execute("INSERT INTO place_fts(place_fts) VALUES('optimize')")
    con.execute("INSERT INTO meta VALUES('format','irannav-search-1')")
    con.execute("INSERT INTO meta VALUES('count',?)", (str(len(rows)),))
    con.commit()
    con.execute("VACUUM")
    con.close()
    print(f"search index: {len(rows)} rows, {os.path.getsize(a.out)/1e6:.1f} MB in {time.time()-t0:.0f}s", flush=True)
    if len(rows) < 50:
        sys.exit("too few named features")


if __name__ == "__main__":
    main()
