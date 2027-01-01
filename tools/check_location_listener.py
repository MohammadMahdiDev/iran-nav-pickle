#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
اسکن بایت‌کد (خروجی dexdump): هر کلاسی که android.location.LocationListener را پیاده می‌کند
باید هر ۴ متد را خودش داشته باشد (onLocationChanged, onStatusChanged, onProviderEnabled,
onProviderDisabled) و نباید یک لامبدای سنتزشده (ExternalSyntheticLambda) باشد؛ وگرنه روی
اندروید 8.1 (API 27) که متدهای default ندارد، AbstractMethodError رخ می‌دهد.
"""
import re
import sys

IFACE = "Landroid/location/LocationListener;"
NEEDED = {"onLocationChanged", "onStatusChanged", "onProviderEnabled", "onProviderDisabled"}


def main(path):
    text = open(path, encoding="utf-8", errors="replace").read()
    blocks = re.split(r"\nClass #\d+\s*-\s*\n", text)
    found, bad = 0, []
    for b in blocks:
        m = re.search(r"Class descriptor\s*:\s*'([^']+)'", b)
        if not m:
            continue
        cls = m.group(1)
        ifaces = b.split("Interfaces", 1)[1].split("Static fields", 1)[0] if "Interfaces" in b else ""
        if IFACE not in ifaces:
            continue
        found += 1
        vpart = b.split("Virtual methods", 1)[1] if "Virtual methods" in b else ""
        methods = set(re.findall(r"name\s*:\s*'([^']+)'", vpart))
        miss = NEEDED - methods
        print("%s implements LocationListener; methods=%s" % (cls, sorted(methods & NEEDED)))
        if "Lambda" in cls or "$$" in cls:
            bad.append("%s is a synthetic lambda" % cls)
        if miss:
            bad.append("%s missing %s" % (cls, sorted(miss)))
    if found == 0:
        bad.append("no LocationListener implementation found in dex")
    if bad:
        print("FAIL:\n  " + "\n  ".join(bad))
        sys.exit(1)
    print("LocationListener bytecode OK (%d class)" % found)


if __name__ == "__main__":
    main(sys.argv[1])
