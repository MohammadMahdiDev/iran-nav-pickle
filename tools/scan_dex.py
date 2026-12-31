#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
اسکن بایت‌کد dex برای اطمینان از:
  ۱) نبود ارجاع آویزان داخلی (متد/فیلد کلاس‌های خود برنامه و کتابخانهٔ همراهش در dex تعریف نشده باشد)
  ۲) نبود متد/کلاس فریم‌ورک با API بالاتر از ۲۷ (در برابر android.jar اندروید 8.1 مقایسه می‌شود)

استفاده:
    python3 tools/scan_dex.py --apk build/iran-nav-v1.0.0.apk --dexdump <dexdump> --android-jar <android-27/android.jar>
"""
import argparse
import os
import re
import subprocess
import sys
import tempfile
import zipfile

REF_RE = re.compile(r"(L[^;\s]+;)\.([A-Za-z0-9_$<>]+):(\([^)]*\)\S+)")
FIELD_RE = re.compile(r"(L[^;\s]+;)\.([A-Za-z0-9_$<>]+):([^\(\s]+)\s+// field@")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk", required=True)
    ap.add_argument("--dexdump", required=True)
    ap.add_argument("--android-jar", required=True)
    args = ap.parse_args()

    tmp = tempfile.mkdtemp(prefix="dexscan-")
    z = zipfile.ZipFile(args.apk)
    dex_files = [n for n in z.namelist() if n.endswith(".dex")]
    if not dex_files:
        print("خطا: هیچ فایل dex در APK نیست")
        return 2

    defined_methods = set()
    defined_fields = set()
    defined_classes = set()
    hierarchy = {}
    method_refs = set()
    field_refs = set()
    referenced_classes = set()

    for n in dex_files:
        p = os.path.join(tmp, os.path.basename(n))
        with open(p, "wb") as f:
            f.write(z.read(n))
        out = subprocess.run([args.dexdump, "-d", p], capture_output=True, text=True, errors="replace").stdout
        cls = None
        section = ""
        cur_name = cur_type = None
        for line in out.split("\n"):
            s = line.strip()
            m = re.match(r"Class descriptor\s*:\s*'(L[^;]+;)'", s)
            if m:
                cls = m.group(1)
                defined_classes.add(cls)
                hierarchy.setdefault(cls, ["", []])
                section = ""
                continue
            ms = re.match(r"Superclass\s*:\s*'(L[^;]+;)'", s)
            if ms and cls:
                hierarchy[cls][0] = ms.group(1)
                continue
            mi = re.match(r"#\d+\s*:\s*'(L[^;]+;)'", s)
            if mi and cls and section == "":
                hierarchy[cls][1].append(mi.group(1))
                continue
            if s.startswith("Direct methods") or s.startswith("Virtual methods"):
                section = "method"
                continue
            if s.startswith("Static fields") or s.startswith("Instance fields"):
                section = "field"
                continue
            if section == "method":
                mn = re.match(r"name\s*:\s*'([^']+)'", s)
                if mn:
                    cur_name = mn.group(1)
                    continue
                mt = re.match(r"type\s*:\s*'([^']+)'", s)
                if mt and cur_name:
                    cur_type = mt.group(1)
                    defined_methods.add((cls, cur_name, cur_type))
                    cur_name = None
                    continue
            if section == "field":
                fn = re.match(r"name\s*:\s*'([^']+)'", s)
                if fn:
                    cur_name = fn.group(1)
                    continue
                ft = re.match(r"type\s*:\s*'([^']+)'", s)
                if ft and cur_name:
                    defined_fields.add((cls, cur_name, ft.group(1)))
                    cur_name = None
                    continue
            if "invoke-" in line or "filled-new-array" in line or "const-class" in line:
                for cm in REF_RE.finditer(line):
                    method_refs.add((cm.group(1), cm.group(2), cm.group(3)))
                if "const-class" in line:
                    tm = re.search(r"(L[^;\s]+;)", line)
                    if tm:
                        referenced_classes.add(tm.group(1))
            if any(op in line for op in ("iget", "iput", "sget", "sput")):
                for fm in FIELD_RE.finditer(line):
                    field_refs.add((fm.group(1), fm.group(2), fm.group(3)))
            for tm in re.findall(r"(L[^;\s]+;)", line):
                referenced_classes.add(tm)

    errors = []
    ANDROID_PREFIX = ("Landroid/", "Landroidx/", "Ldalvik/", "Lorg/json/", "Lorg/xml/", "Lorg/w3c/")
    PLATFORM_PREFIX = ("Ljava/", "Ljavax/", "Lkotlin/", "Lorg/intellij/", "Lorg/jetbrains/")
    android_refs = set()

    def resolve(cls, name, desc, kind):
        """بررسی عضو در کلاس و سلسله‌مراتب داخلی؛ خروجی: (پیدا شد؟، اجداد بیرونی)"""
        seen = set()
        stack = [cls]
        externals = []
        while stack:
            k = stack.pop()
            if k in seen:
                continue
            seen.add(k)
            if kind == "M" and (k, name, desc) in defined_methods:
                return True, externals
            if kind == "F" and (k, name, desc) in defined_fields:
                return True, externals
            if k in hierarchy:
                sup, ifs = hierarchy[k]
                if sup:
                    stack.append(sup)
                stack.extend(ifs)
            else:
                externals.append(k)
        return False, externals

    def check_internal(c, name, desc, kind):
        found, externals = resolve(c, name, desc, kind)
        if found:
            return
        android_ext = [x for x in externals if x.startswith(ANDROID_PREFIX)]
        other_ok = any(x.startswith(PLATFORM_PREFIX) for x in externals)
        if android_ext:
            for x in android_ext:
                android_refs.add((kind, x, name, desc))
            return
        if other_ok or not externals:
            if not externals:
                errors.append(("ارجاع آویزان داخلی" if kind == "M" else "فیلد آویزان داخلی") + f": {c}.{name}:{desc}")
            return
        # کلاس بیرونی ناشناخته
        errors.append(f"ارجاع به کلاس بیرونی تعریف‌نشده در dex: {c}.{name}:{desc} -> {externals[:2]}")

    for (c, name, t) in sorted(method_refs):
        if c in defined_classes:
            check_internal(c, name, t, "M")
        elif not c.startswith(ANDROID_PREFIX + PLATFORM_PREFIX) and not c.startswith("[") and "." not in c[1:-1]:
            errors.append(f"ارجاع به کلاس بیرونی ناموجود: {c}.{name}{t}")
        elif c.startswith(ANDROID_PREFIX):
            android_refs.add(("M", c, name, t))
    for (c, name, t) in sorted(field_refs):
        if c in defined_classes:
            check_internal(c, name, t, "F")
        elif c.startswith(ANDROID_PREFIX):
            android_refs.add(("F", c, name, t))

    # ۲) اعضای فریم‌ورک اندروید باید در API 27 وجود داشته باشند
    if android_refs:
        javac = os.path.join(os.path.dirname(os.path.dirname(args.dexdump)) if os.path.basename(os.path.dirname(args.dexdump)) == "build-tools" else "", "")
        # javac/java از JAVA_HOME یا PATH
        src = os.path.join(os.path.dirname(os.path.abspath(__file__)), "ApiCheck.java")
        cls_dir = os.path.join(tmp, "j")
        os.makedirs(cls_dir, exist_ok=True)
        java_bin = os.environ.get("JAVA_HOME", "")
        javac = os.path.join(java_bin, "bin", "javac") if java_bin else "javac"
        java = os.path.join(java_bin, "bin", "java") if java_bin else "java"
        c = subprocess.run([javac, "-d", cls_dir, src], capture_output=True, text=True)
        if c.returncode != 0:
            print("خطا در کامپایل ApiCheck:", c.stderr)
            return 2
        stdin = "\n".join("\t".join(r) for r in sorted(android_refs)) + "\n"
        r = subprocess.run([java, "-cp", cls_dir, "ApiCheck", args.android_jar], input=stdin, capture_output=True, text=True)
        for line in r.stdout.split("\n"):
            if line.startswith(("MISSING_", "ERR_")):
                errors.append("API>27 یا ناموجود در API 27: " + line)
        print(r.stdout.strip().split("\n")[-1] if r.stdout.strip() else r.stderr[:300])

    print(f"کلاس‌های تعریف‌شده: {len(defined_classes)} · متدهای تعریف‌شده: {len(defined_methods)} · "
          f"ارجاع متد: {len(method_refs)} · ارجاع فیلد: {len(field_refs)}")
    if errors:
        print(f"❌ {len(errors)} خطا:")
        for e in errors[:80]:
            print("  -", e)
        return 1
    print("✅ اسکن dex سالم است: هیچ ارجاع آویزان داخلی و هیچ متد API > 27 پیدا نشد.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
