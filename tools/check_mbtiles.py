#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""گزارش پوشش MBTiles: لایه‌های لازم و خیابان‌های هدف مرکز تا شرق تهران. در صورت کمبود → exit 1."""
import gzip
import sqlite3
import sys

import mapbox_vector_tile

REQUIRED = ["building", "road", "park", "place", "poi", "traffic_calming", "speed_camera", "landuse", "water"]
TARGETS = {"محلاتی": "Mahallati", "سعیدی": "Ayatollah Saeedi", "خاوران": "Khavaran", "مینای": "Mina (N/S)",
           "ولیعصر": "Valiasr", "انقلاب": "Enghelab", "امام علی": "Imam Ali"}
ALLEY = ("residential", "living", "service")


def main(path, z=14):
    c = sqlite3.connect(path)
    meta = dict(c.execute("select name, value from metadata"))
    print("bounds:", meta.get("bounds"), "zoom:", meta.get("minzoom"), "-", meta.get("maxzoom"))
    for zl, n in c.execute("select zoom_level, count(*) from tiles group by zoom_level"):
        print("  z%d: %d tiles" % (zl, n))
    counts, names, classes = {}, set(), {}
    for (data,) in c.execute("select tile_data from tiles where zoom_level=?", (z,)):
        if data[:2] == b"\x1f\x8b":
            data = gzip.decompress(data)
        for lname, layer in mapbox_vector_tile.decode(data).items():
            feats = layer["features"]
            counts[lname] = counts.get(lname, 0) + len(feats)
            for f in feats:
                p = f.get("properties", {})
                if lname == "road":
                    if p.get("name"):
                        names.add(p["name"])
                    classes[p.get("class")] = classes.get(p.get("class"), 0) + 1
                if lname == "place" and p.get("name"):
                    names.add(p["name"])
    print("features per layer @z%d (tile-duplicated):" % z)
    for k in sorted(counts):
        print("  %-16s %d" % (k, counts[k]))
    print("road classes:", {k: v for k, v in sorted(classes.items(), key=lambda x: -x[1])})
    bad = [l for l in REQUIRED if counts.get(l, 0) == 0]
    # traffic_calming / speed_camera ممکن است فقط در z بالاتر باشند
    if bad:
        for (data,) in c.execute("select tile_data from tiles where zoom_level=(select max(zoom_level) from tiles)"):
            if data[:2] == b"\x1f\x8b":
                data = gzip.decompress(data)
            for lname, layer in mapbox_vector_tile.decode(data).items():
                if lname in bad and layer["features"]:
                    bad.remove(lname)
            if not bad:
                break
    missing = []
    for fa, en in TARGETS.items():
        hit = sorted(n for n in names if fa in n)[:3]
        print("  %-18s %s" % (en, ("OK " + " | ".join(hit)) if hit else "MISSING"))
        if not hit:
            missing.append(en)
    print("alley-class road segments:", sum(classes.get(k, 0) for k in ALLEY))
    if bad:
        print("FAIL missing layers:", bad)
    if len(missing) > 1:
        print("FAIL missing target streets:", missing)
    if bad or len(missing) > 1:
        sys.exit(1)
    print("mbtiles coverage OK")


if __name__ == "__main__":
    main(sys.argv[1])
