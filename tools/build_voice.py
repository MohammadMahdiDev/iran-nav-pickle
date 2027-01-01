#!/usr/bin/env python3
"""ساخت بستهٔ صوتی آفلاین «سخنگوی فارسی» از voice/phrases.tsv (فقط در CI اجرا می‌شود).

هر سطر phrases.tsv: «شناسه<TAB>متن فارسی». برای هر شناسه:
  Piper (صدای fa_IR) → WAV → ffmpeg: بریدن سکوت ابتدا/انتها + loudnorm (≈ -16 LUFS) → Opus در .ogg (mono، 28kbps)
خروجی: <out>/<id>.ogg و <out>/manifest.json با {version, voice, license, sourceHash, clips:[{id, file, durationMs, text}]}.
sourceHash = sha256(phrases.tsv + این اسکریپت + نام صدا) تا CI فقط وقتی لازم است دوباره بسازد.
جایگزینی با صدای ضبط‌شدهٔ انسانی: فقط فایل‌های هم‌نام <id>.ogg را عوض کنید (manifest لازم نیست تغییر کند).

Usage: build_voice.py --model fa_IR-amir-medium.onnx --out app/src/main/assets/voice [--check-hash]
"""
import argparse, hashlib, json, os, subprocess, sys, tempfile, wave

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PHRASES = os.path.join(ROOT, "voice", "phrases.tsv")
BITRATE = "28k"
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


def source_hash(voice_name):
    h = hashlib.sha256()
    h.update(open(PHRASES, "rb").read())
    h.update(open(os.path.abspath(__file__), "rb").read())
    h.update(voice_name.encode())
    return h.hexdigest()


def synth(voice, text, path):
    with wave.open(path, "wb") as w:
        if hasattr(voice, "synthesize_wav"):      # piper-tts ≥ 1.3
            voice.synthesize_wav(text, w)
        else:                                     # piper-tts 1.2
            voice.synthesize(text, w)


def process(src, dst):
    # سکوت ابتدا و انتها (با وارونه‌سازی)، یکسان‌سازی بلندی، ۴۸kHz (نرخ بومی Opus)، mono
    af = ("silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.03,areverse,"
          "silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.06,areverse,"
          "apad=pad_dur=0.08,loudnorm=I=-16:TP=-1.5:LRA=11")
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
    clips, total = [], 0
    with tempfile.TemporaryDirectory() as tmp:
        for cid, text in read_phrases():
            wav = os.path.join(tmp, cid + ".wav")
            synth(voice, text, wav)
            dst = os.path.join(a.out, cid + ".ogg")
            process(wav, dst)
            ms = duration_ms(dst)
            size = os.path.getsize(dst)
            total += size
            assert 150 < ms < 6000, (cid, ms)
            clips.append({"id": cid, "file": cid + ".ogg", "durationMs": ms, "text": text})
            print("%-22s %5d ms %6d B  %s" % (cid, ms, size, text))
    json.dump({"version": 1, "voice": a.voice_name, "license": a.license, "format": "opus/ogg mono " + BITRATE,
               "loudness": "-16 LUFS", "sourceHash": sh, "clips": clips},
              open(man_path, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("clips=%d total=%d bytes" % (len(clips), total))
    if total > MAX_TOTAL:
        sys.exit("voice pack too large: %d" % total)


if __name__ == "__main__":
    main()
