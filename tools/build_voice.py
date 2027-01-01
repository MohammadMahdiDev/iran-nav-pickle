#!/usr/bin/env python3
"""ساخت بستهٔ صوتی آفلاین «سخنگوی فارسی» از voice/phrases.tsv و voice/osmand.tsv (فقط در CI اجرا می‌شود).

v3.6.0 (به‌روز): صدای پیش‌فرض = صدای زنانهٔ رسمی پروژه (voice/source/female-v2/<id>.mp3، ساخته‌شده با Gemini TTS
صدای Kore؛ همهٔ ۵۵ شناسهٔ phrases.tsv) → سکوت‌بری + loudnorm ≈ -16 LUFS + Opus 28k، بدون تغییر سرعت → fem_<id>.ogg.
OsmAnd (×۱٫۵) «سخنگوی مرد» و Piper جایگزین می‌مانند. نمونه: voice/samples/sample-female-v2.ogg.

v3.6.0: صدای پیش‌فرض = صدای ضبط‌شدهٔ انسانی فارسی OsmAnd (GPLv3، commit ثابت در osmand.tsv) → atempo=1.5
(گام صدا حفظ می‌شود) → سکوت‌بری فشرده → loudnorm ≈ -16 LUFS → Opus. شناسه‌ها `osm_*`.
Piper fa_IR-amir (CC0) برای عبارت‌هایی که OsmAnd ندارد و به‌عنوان صدای جایگزین «مصنوعی» می‌ماند
(length_scale 0.95، noise_scale 0.55، noise_w 0.75، EQ ملایم ضدتیزی؛ همان بلندی).
نمونه‌های شنیداری: voice/samples/sample-osmand-fa-1.5x.ogg و sample-piper-amir.ogg (یک بار کامیت، پیوست ریلیز).

هر سطر phrases.tsv: «شناسه<TAB>متن فارسی». برای هر شناسه:
  Piper (صدای fa_IR) → WAV → ffmpeg: بریدن سکوت ابتدا/انتها + loudnorm (≈ -16 LUFS) → Opus در .ogg (mono، 28kbps)
خروجی: <out>/<id>.ogg و <out>/manifest.json با {version, voice, license, sourceHash, clips:[{id, file, durationMs, text}]}.
sourceHash = sha256(phrases.tsv + این اسکریپت + نام صدا) تا CI فقط وقتی لازم است دوباره بسازد.
جایگزینی با صدای ضبط‌شدهٔ انسانی: فقط فایل‌های هم‌نام <id>.ogg را عوض کنید (manifest لازم نیست تغییر کند).

Usage: build_voice.py --model fa_IR-amir-medium.onnx --out app/src/main/assets/voice [--check-hash]
"""
import argparse, hashlib, json, os, re, subprocess, sys, tempfile, urllib.request, wave

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PHRASES = os.path.join(ROOT, "voice", "phrases.tsv")
OSMAND = os.path.join(ROOT, "voice", "osmand.tsv")
SAMPLES = os.path.join(ROOT, "voice", "samples")
FEMALE_DIR = os.path.join(ROOT, "voice", "source", "female-v2")
FEMALE_PREFIX = "fem_"
OSMAND_REPO = "osmandapp/OsmAnd-resources"
BITRATE = "28k"
PIPER_CFG = dict(length_scale=0.95, noise_scale=0.55, noise_w_scale=0.75)
# جمله‌های نمونه (همان ترتیب VoiceSequencer.humanPlan / piperPlan)
SAMPLE_HUMAN = [["osm_after", "osm_200", "osm_meters", "osm_right"],
                ["osm_after", "osm_1000", "osm_and", "osm_500", "osm_meters", "osm_roundabout", "osm_and", "osm_take", "osm_3rd", "osm_exit"],
                ["now", "osm_left_sl"],
                ["osm_attention", "alert_camera", "limit_60"],
                ["osm_reached_destination", "dest_right"]]
SAMPLE_PIPER = [["dist_200m", "turn_right"], ["dist_1_5km", "roundabout_exit_3"], ["now", "slight_left"],
                ["alert_camera", "limit_60"], ["alert_arrived", "dest_right"]]
SAMPLE_FEMALE = [[FEMALE_PREFIX + c for c in s] for s in SAMPLE_PIPER]
MAX_TOTAL = 4 * 1024 * 1024


def read_phrases():
    out = []
    for line in open(PHRASES, encoding="utf-8"):
        line = line.rstrip("\n")
        if not line.strip() or line.startswith("#"):
            continue
        cid, text = line.split("\t", 1)
        out.append((cid.strip(), text.strip()))
    ids = [c for c, _ in out]
    assert len(ids) == len(set(ids)), "duplicate ids"
    return out


def read_osmand():
    sha, out = None, []
    for line in open(OSMAND, encoding="utf-8"):
        line = line.rstrip("\n")
        m = re.search(r"commit ثابت \(pin\): ([0-9a-f]{40})", line)
        if m:
            sha = m.group(1)
        if not line.strip() or line.startswith("#"):
            continue
        cid, fn = line.split("\t", 1)
        out.append((cid.strip(), fn.strip()))
    assert sha, "osmand.tsv: pinned commit missing"
    return sha, out


def source_hash(voice_name):
    h = hashlib.sha256()
    h.update(open(PHRASES, "rb").read())
    h.update(open(OSMAND, "rb").read())
    h.update(open(os.path.abspath(__file__), "rb").read())
    h.update(voice_name.encode())
    if os.path.isdir(FEMALE_DIR):
        for fn in sorted(os.listdir(FEMALE_DIR)):
            h.update(fn.encode())
            h.update(open(os.path.join(FEMALE_DIR, fn), "rb").read())
    return h.hexdigest()


def synth(voice, text, path):
    cfg = None
    try:
        from piper import SynthesisConfig         # piper-tts ≥ 1.3
        cfg = SynthesisConfig(**PIPER_CFG)
    except Exception as e:
        print("SynthesisConfig unavailable (%s) — model defaults" % e)
    with wave.open(path, "wb") as w:
        if hasattr(voice, "synthesize_wav"):
            if cfg is not None:
                voice.synthesize_wav(text, w, syn_config=cfg)
            else:
                voice.synthesize_wav(text, w)
        else:                                     # piper-tts 1.2
            voice.synthesize(text, w)


# Piper: EQ ملایم (کمی گرمی ۲۰۰Hz، کاهش تیزی ۴–۷kHz) بدون افکت؛ OsmAnd: ۱٫۵ برابر تندتر با حفظ گام (atempo)
PRE = {"piper": "highpass=f=70,equalizer=f=200:t=q:w=1:g=1.5,equalizer=f=4500:t=q:w=1.2:g=-2,equalizer=f=7000:t=q:w=1:g=-2.5,",
       "osmand": "highpass=f=70,afftdn=nr=10:nf=-36,atempo=1.5,",
       "female": "highpass=f=60,"}   # ضبط تمیز TTS؛ سرعت دست نمی‌خورد
# کف نویز ضبط OsmAnd ≈ -38dB است؛ آستانهٔ سکوت‌بری باید بالاتر از آن باشد
THRESH = {"piper": "-42dB", "osmand": "-32dB", "female": "-45dB"}


def process(src, dst, kind="piper"):
    # سکوت ابتدا و انتها (با وارونه‌سازی، فشرده)، یکسان‌سازی بلندی، ۴۸kHz (نرخ بومی Opus)، mono
    af = (PRE[kind] +
          "silenceremove=start_periods=1:start_threshold=%s:start_silence=0.02,areverse,"
          "silenceremove=start_periods=1:start_threshold=%s:start_silence=0.04,areverse," % (THRESH[kind], THRESH[kind]) +
          "apad=pad_dur=0.05,loudnorm=I=-16:TP=-1.5:LRA=11")
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", src, "-af", af, "-ac", "1", "-ar", "48000",
                    "-c:a", "libopus", "-b:a", BITRATE, "-application", "voip", "-map_metadata", "-1", dst], check=True)


def duration_ms(path):
    r = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", path],
                       check=True, capture_output=True, text=True)
    return int(round(float(r.stdout.strip()) * 1000))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--voice-name", default="piper fa_IR-amir-medium")
    ap.add_argument("--license", default="CC0 (dataset: datacula.com/tts-databases) — rhasspy/piper-voices")
    ap.add_argument("--out", required=True)
    ap.add_argument("--check-hash", action="store_true", help="exit 0 with 'fresh' if manifest already matches")
    a = ap.parse_args()
    sh = source_hash(a.voice_name)
    man_path = os.path.join(a.out, "manifest.json")
    if a.check_hash:
        try:
            ok = json.load(open(man_path, encoding="utf-8")).get("sourceHash") == sh
        except Exception:
            ok = False
        print("fresh" if ok else "stale")
        return
    from piper import PiperVoice
    voice = PiperVoice.load(a.model)
    os.makedirs(a.out, exist_ok=True)
    osm_sha, osm = read_osmand()
    clips, total = [], 0
    with tempfile.TemporaryDirectory() as tmp:
        jobs = []
        for cid, fn in osm:
            url = "https://raw.githubusercontent.com/%s/%s/voice/fa/voice/%s" % (OSMAND_REPO, osm_sha, fn)
            src = os.path.join(tmp, "src_" + fn)
            for attempt in range(3):
                try:
                    urllib.request.urlretrieve(url, src); break
                except Exception:
                    if attempt == 2: raise
            jobs.append((cid, src, "osmand", fn))
        missing_fem = []
        for cid, text in read_phrases():
            mp3 = os.path.join(FEMALE_DIR, cid + ".mp3")
            if os.path.isfile(mp3):
                jobs.append((FEMALE_PREFIX + cid, mp3, "female", text))
            else:
                missing_fem.append(cid)
        print("female-v2 clips:", len(read_phrases()) - len(missing_fem), "missing:", missing_fem)
        for cid, text in read_phrases():
            wav = os.path.join(tmp, cid + ".wav")
            synth(voice, text, wav)
            jobs.append((cid, wav, "piper", text))
        for cid, src, kind, text in jobs:
            dst = os.path.join(a.out, cid + ".ogg")
            process(src, dst, kind)
            ms = duration_ms(dst)
            size = os.path.getsize(dst)
            total += size
            assert 150 < ms < 6000, (cid, ms)
            clips.append({"id": cid, "file": cid + ".ogg", "durationMs": ms, "text": text, "source": kind})
            print("%-26s %-6s %5d ms %6d B  %s" % (cid, kind, ms, size, text))
        os.makedirs(SAMPLES, exist_ok=True)
        have = {c["id"] for c in clips}
        samples = [("sample-osmand-fa-1.5x.ogg", SAMPLE_HUMAN), ("sample-piper-amir.ogg", SAMPLE_PIPER)]
        if all(c in have for s in SAMPLE_FEMALE for c in s):
            samples.insert(0, ("sample-female-v2.ogg", SAMPLE_FEMALE))
        for name, seqs in samples:
            make_sample([[os.path.join(a.out, c + ".ogg") for c in s] for s in seqs], os.path.join(SAMPLES, name), tmp)
            print("sample", name, os.path.getsize(os.path.join(SAMPLES, name)), "B")
    n_osm = sum(1 for c in clips if c["source"] == "osmand")
    n_fem = sum(1 for c in clips if c["source"] == "female")
    json.dump({"version": 3, "voice": "fem_*: project's official female voice (Gemini TTS, voice Kore; default) + "
               "osm_*: OsmAnd fa human voice ×1.5 (male) + " + a.voice_name + " (fallback)",
               "license": "fem_*: project owner's own recording (voice/source/female-v2); osm_*: GPLv3 — OsmAnd-resources "
               "voice/fa (see LICENSE-osmand-fa.txt); others: " + a.license,
               "osmandCommit": osm_sha, "format": "opus/ogg mono " + BITRATE,
               "loudness": "-16 LUFS", "sourceHash": sh, "clips": clips},
              open(man_path, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("clips=%d (female %d, osmand %d, piper %d) total=%d bytes" % (len(clips), n_fem, n_osm, len(clips) - n_osm - n_fem, total))
    if total > MAX_TOTAL:
        sys.exit("voice pack too large: %d" % total)


def make_sample(seqs, dst, tmp):
    """هر جمله = کلیپ‌های پشت‌سرهم (مثل MediaPlayer)، بین جمله‌ها ۰٫۷ ثانیه سکوت."""
    pcm = b""
    gap = b"\x00\x00" * int(48000 * 0.7)
    for seq in seqs:
        for f in seq:
            raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", f, "-ac", "1", "-ar", "48000", "-f", "s16le", "-"],
                                 check=True, capture_output=True).stdout
            pcm += raw
        pcm += gap
    raw_path = os.path.join(tmp, "sample.pcm")
    open(raw_path, "wb").write(pcm)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", "48000", "-ac", "1", "-i", raw_path,
                    "-c:a", "libopus", "-b:a", "32k", "-map_metadata", "-1", dst], check=True)

if __name__ == "__main__":
    main()
