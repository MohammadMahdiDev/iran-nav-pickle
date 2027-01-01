#!/usr/bin/env python3
"""کامیت‌های محلی (origin/<branch>..HEAD) را با git-data API روی شاخه می‌گذارد (بدون force).
Usage: python3 tools/push_api.py <branch>   (PAT فقط روی api.github.com تزریق می‌شود)"""
import base64, json, os, subprocess, sys, urllib.request, urllib.error

REPO = "MohammadMahdiDev/iran-nav-pickle"
API = "https://api.github.com/repos/" + REPO
BR = sys.argv[1]
assert BR not in ("main", "v2-maplibre"), "protected branch"


def git(*a, binary=False):
    out = subprocess.run(["git"] + list(a), check=True, capture_output=True).stdout
    return out if binary else out.decode()


def call(method, path, body=None):
    req = urllib.request.Request(API + path, method=method, data=None if body is None else json.dumps(body).encode(),
                                 headers={"Accept": "application/vnd.github+json", "User-Agent": "hark", "Content-Type": "application/json",
                                          **({"Authorization": "Bearer " + os.environ["GH_TOKEN"]} if os.environ.get("GH_TOKEN") else {})})
    try:
        with urllib.request.urlopen(req, timeout=180) as r:
            return json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        sys.exit("HTTP %s %s %s: %s" % (e.code, method, path, e.read()[:400]))


remote = call("GET", "/git/ref/heads/" + BR)["object"]["sha"]
base = git("rev-parse", "origin/" + BR).strip()
if remote != base:
    sys.exit("remote %s != local origin/%s %s" % (remote, BR, base))
parent = remote
for c in git("rev-list", "--reverse", base + "..HEAD").split():
    tree = []
    for line in git("diff", "--name-status", "--no-renames", c + "^", c).splitlines():
        st, path = line.split("\t", 1)
        if st == "D":
            tree.append({"path": path, "mode": "100644", "type": "blob", "sha": None}); continue
        blob = call("POST", "/git/blobs", {"content": base64.b64encode(git("show", "%s:%s" % (c, path), binary=True)).decode(), "encoding": "base64"})
        tree.append({"path": path, "mode": git("ls-tree", c, "--", path).split()[0], "type": "blob", "sha": blob["sha"]})
    nt = call("POST", "/git/trees", {"base_tree": call("GET", "/git/commits/" + parent)["tree"]["sha"], "tree": tree})
    if nt["sha"] != git("rev-parse", c + "^{tree}").strip():
        sys.exit("tree mismatch for " + c)
    an, ae, ad = git("log", "-1", "--format=%an%x00%ae%x00%aI", c).strip().split("\x00")
    parent = call("POST", "/git/commits", {"message": git("log", "-1", "--format=%B", c), "tree": nt["sha"], "parents": [parent],
                                           "author": {"name": an, "email": ae, "date": ad}})["sha"]
    print("pushed", c[:8], "->", parent[:8])
call("PATCH", "/git/refs/heads/" + BR, {"sha": parent, "force": False})
print(BR, "->", parent)
