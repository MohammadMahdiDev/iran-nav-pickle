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
- run 53063016554: گلیف‌ها ✅ (بررسی جهت سبز)، MBTiles ✅ (۲۷۶۵ کاشی، ۱۴٫۵ مگابایت، همهٔ خیابان‌های هدف پیدا شد)، JUnit + assembleRelease ✅ (APKها: arm64 ≈ ۲۸٫۶MB، armv7 ≈ ۲۵٫۴MB، universal ≈ ۳۷MB)، امضای v2/v3 ✅؛ مرحلهٔ بررسی ایستا به‌خاطر grep اشتباه `sdkVersion` (aapt2 می‌نویسد `minSdkVersion`) شکست خورد ← اصلاح شد و دوباره push شد.
- باقی‌مانده: سبز شدن کامل، دیدن آرتیفکت `checks` (glyph-check-*.png، preview-*.png، update-compat.txt)، انتشار خودکار ریلیز `app-v3.0.0`.
