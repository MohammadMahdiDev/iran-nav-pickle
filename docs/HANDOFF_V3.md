# تحویل کار v3 (پرامپت ادامه برای هوش مصنوعی بعدی)

**مخزن:** `MohammadMahdiDev/iran-nav-pickle` (عمومی) · **شاخه:** `v3-maplibre` (ساخته‌شده از `v2-maplibre`).
به `main` و `v2-maplibre` دست نزن؛ هرگز force-push نکن. پیام کامیت‌ها فارسی.

## قواعد کار
- PAT فقط روی `api.github.com` تزریق می‌شود (`curl -H "User-Agent: hark" https://api.github.com/...`)؛ `git clone/push` احراز هویت نمی‌شود. خواندن با tarball/contents، نوشتن با git-data API (blob → tree → commit → PATCH ref).
- همهٔ بیلد/تست/تولید دارایی در GitHub Actions: `.github/workflows/android-v3.yml` (Gradle را محلی اجرا نکن).
- ادعای تست روی گوشی/مانیتور واقعی ممنوع.
- مشخصات کامل مالک: MapLibre Native `org.maplibre.gl:android-sdk:11.11.0`، Honor X9b عمودی (arm64-v8a) و FYT UIS8141E افقی 1024×600 (armeabi-v7a، اندروید 8.1/API 27، رم ۲ گیگ)، minSdk 27، امضای v2.

## انجام‌شده
1. **ریشهٔ وارونگی فارسی:** در `tools/build_glyphs.py` آرایهٔ SDF از قبل بالا-به-پایین بود (چندضلعی‌ها با `y_img = H - y_font` رسم می‌شوند) ولی v2 یک `bitmap[::-1]` اضافه می‌زد ← همهٔ گلیف‌ها عمودی وارونه. حذف شد. متریک‌ها (`top = ymax - ascender`، `left = xmin`) مطابق node-fontnik درست بودند. بازه‌های FE70–FEFF و FB50–FDFF تولید می‌شوند. MapLibre Native شکل‌دهی عربی و bidi را با ICU داخلی انجام می‌دهد (پلاگین RTL فقط برای GL JS است).
2. `tools/check_glyphs.py`: مقایسهٔ هر گلیف PBF با راستر FreeType (IoU درست/وارونه/آینه‌ای) + تصویر برچسب‌های فارسی (چیدمان مثل MapLibre) — در CI اجرا می‌شود و آرتیفکت `checks` می‌سازد. محلی روی خروجی اصلاح‌شده بررسی و تصویر دیده شد: متصل و راست‌به‌چپ و سرپا.
3. گلیف‌ها دیگر کامیت نمی‌شوند (`.gitignore`)؛ CI با نام پوشه‌های `Vazirmatn-Regular` و `Vazirmatn-Bold` می‌سازد. `MapAssets` نشانگر را به `3.0.0` و پوشه را به `glyphs_v3` برد تا گلیف‌های وارونهٔ v2 روی دستگاه جایگزین شوند.
4. MBTiles در CI از Geofabrik برای `BBOX=51.33,35.60,51.53,35.80` (z10–16) با `tools/build_mbtiles.py` ساخته و با `tools/check_mbtiles.py` (لایه‌های لازم + خیابان‌های هدف) بررسی می‌شود؛ cache بر اساس هش اسکریپت.
5. تم شبانهٔ «لاجورد و زر» (`LAPIS_GOLD`، پیش‌فرض) در `theme/Theme.kt`؛ حالت افقی همیشه رانندگی سه‌بعدی، عمودی پیش‌فرض دوبعدی (`driving_mode_port`)؛ انیمیشن ۱۲۰۰ms.
6. امضا: keystore انتشار PKCS12 (alias `irannav`) ساخته و فقط در Secrets مخزن ذخیره شد: `RELEASE_KEYSTORE_B64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_PASSWORD` (alias ثابت `irannav` در Gradle؛ secret جدا برای alias حذف شد چون GitHub هر جای لاگ را که «irannav» داشت ماسک می‌کرد). v2.0.x با کلید debug نامعلوم امضا شده بود ← v3 روی v2 نصب نمی‌شود (حذف نسخهٔ قبل لازم است).
7. Gradle: `splits.abi` (arm64-v8a، armeabi-v7a، universal)، حذف x86 از jniLibs، versionCode 30000 / versionName 3.0.0.
8. CI: تست‌های JUnit، assembleRelease، apksigner (v2)، aapt2 (sdk 27، ACCESS_NETWORK_STATE)، اسکن dexdump برای LocationListener (`tools/check_location_listener.py`)، مقایسهٔ گواهی با v2.0.1، و انتشار ریلیز `app-v3.0.0` با `gh` و `GITHUB_TOKEN`.

## وضعیت / باقی‌مانده
(پس از هر push به‌روز می‌شود — بخش «آخرین وضعیت» پایین را ببین)

## آخرین وضعیت
- run 53063919403 (کامیت d788f26) **سبز** شد و ریلیز `app-v3.0.0` خودکار منتشر شد: arm64-v8a ≈ ۲۸٫۶MB، armeabi-v7a ≈ ۲۵٫۴MB، universal ≈ ۳۷٫۰MB + `glyph-check-regular.png`.
- بررسی‌ها: جهت گلیف ✅، پوشش MBTiles ✅ (۲۷۶۵ کاشی z10–16، ۱۵٫۲MB؛ محلاتی، آیت‌الله سعیدی، خاوران، مینای شمالی/جنوبی، ولیعصر، انقلاب، امام علی)، JUnit ✅، امضای v2+v3 ✅، minSdk 27 ✅، ACCESS_NETWORK_STATE ✅، بدون x86 ✅، `MainActivity$locationListener$1` با هر ۴ متد و بدون لامبدا ✅.
- گواهی v2.0.1 = `CN=Android Debug` (SHA-256 240b0853…) ≠ گواهی v3 = `CN=IranNav Release` (SHA-256 1a6599f7…) ← **نصب روی v2 ممکن نیست؛ ابتدا حذف**.
- آخرین push: اصلاح برچسب‌های برعکسِ فقط در ابزار پیش‌نمایش `tools/preview_mbtiles.py` (bidi دوباره روی Pillow+raqm) — ربطی به اپ ندارد.
- باقی‌مانده / پیشنهاد: تست واقعی روی Honor X9b و FYT UIS8141E توسط مالک (هرگز روی دستگاه واقعی تست نشده)؛ در صورت مشکل، `filesDir/last_crash.txt` را بفرستد. گزینه‌های بعدی: اسکرین‌شات خودکار با امولاتور در CI، گسترش BBOX در `android-v3.yml`.
