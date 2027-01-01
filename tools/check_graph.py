#!/usr/bin/env python3
"""بررسی فایل `.graph` (قالب tools/build_graph.py): سازگاری آفست‌ها و یک مسیر نمونهٔ خودرو با Dijkstra.
استفاده: check_graph.py FILE [--route lat1,lon1,lat2,lon2 --min-km X --max-km Y]"""
import argparse
import heapq
import math
import struct
import sys


def hav(a, b, c, d):
    r = 6371008.8
    p1, p2 = math.radians(a), math.radians(c)
    h = math.sin((p2 - p1) / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(math.radians(d - b) / 2) ** 2
    return 2 * r * math.asin(min(1, math.sqrt(h)))


def load(path):
    d = open(path, "rb").read()
    assert d[:4] == b"IRNG", "magic"
    ver, N, S, G, A, NC, NB, mla, mlo, cell, gw, gh, ge = struct.unpack_from("<13i", d, 4)
    assert ver == 1
    o = 56
    nodes = struct.unpack_from(f"<{2 * N}i", d, o); o += 8 * N
    aoff = struct.unpack_from(f"<{N + 1}i", d, o); o += 4 * (N + 1)
    adj = struct.unpack_from(f"<{2 * A}i", d, o); o += 8 * A
    segs = [struct.unpack_from("<iiiiiHBB", d, o + 24 * i) for i in range(S)]; o += 24 * S
    o += 8 * G
    goff = struct.unpack_from(f"<{gw * gh + 1}i", d, o); o += 4 * (gw * gh + 1) + 4 * ge
    noff = struct.unpack_from(f"<{NC + 1}i", d, o); o += 4 * (NC + 1)
    assert o + NB == len(d), f"size mismatch {o + NB} != {len(d)}"
    assert aoff[-1] == A and goff[-1] == ge and noff[-1] == NB
    assert all(0 <= s[0] < N and 0 <= s[1] < N for s in segs)
    return dict(N=N, S=S, nodes=nodes, aoff=aoff, adj=adj, segs=segs)


def route(g, a, b):
    nodes, segs, adj, aoff = g["nodes"], g["segs"], g["adj"], g["aoff"]

    def near(lat, lon):
        best, bi = 1e18, -1
        for i in range(g["N"]):
            dd = (nodes[2 * i] / 1e6 - lat) ** 2 + (nodes[2 * i + 1] / 1e6 - lon) ** 2
            if dd < best:
                e0, e1 = aoff[i], aoff[i + 1]
                if any(adj[2 * e + 1] & (1 << 30) for e in range(e0, e1)):
                    best, bi = dd, i
        return bi

    s, t = near(*a), near(*b)
    dist = {s: 0.0}
    pq = [(0.0, s)]
    while pq:
        du, u = heapq.heappop(pq)
        if u == t:
            return du
        if du > dist.get(u, 1e18):
            continue
        for e in range(aoff[u], aoff[u + 1]):
            v, p = adj[2 * e], adj[2 * e + 1]
            if not p & (1 << 30):
                continue
            nd = du + segs[p & 0x1FFFFFFF][2] / 10.0
            if nd < dist.get(v, 1e18):
                dist[v] = nd
                heapq.heappush(pq, (nd, v))
    return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("file")
    ap.add_argument("--route", default="")
    ap.add_argument("--min-km", type=float, default=0)
    ap.add_argument("--max-km", type=float, default=1e9)
    x = ap.parse_args()
    g = load(x.file)
    car = sum(1 for s in g["segs"] if s[7] & 1)
    ow = sum(1 for s in g["segs"] if s[7] & 4)
    print(f"{x.file}: nodes {g['N']} segs {g['S']} car {car} oneway {ow} — format OK")
    if x.route:
        q = [float(v) for v in x.route.split(",")]
        km = route(g, (q[0], q[1]), (q[2], q[3]))
        straight = hav(*q) / 1000
        print(f"car route {q}: {None if km is None else round(km / 1000, 2)} km (straight {straight:.2f} km)")
        if km is None or not (x.min_km <= km / 1000 <= x.max_km):
            sys.exit("route check failed")


if __name__ == "__main__":
    main()
