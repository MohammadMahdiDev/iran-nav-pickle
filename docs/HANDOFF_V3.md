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

## v3.1.0 (انجام‌شده در این دور)
9. **«۰» سرعت‌سنج:** بیضی توپرِ ریز v3.0 (که مثل نقطه دیده می‌شد) حذف شد؛ هندسه در `core/SpeedDigits.kt` (بیضی توخالی: پهنا 0.40، ارتفاع 0.50، ضخامت 0.11، پیشروی 0.56 × textSize؛ ≈ ۷۵٪ ارتفاع «۸») و `SpeedometerView.drawSpeedDigits` از آن استفاده می‌کند. تست `SpeedDigitsTest` + `tools/render_speed_digits.py` (ثابت‌ها را با regex از همان فایل Kotlin می‌خواند، ۰..۲۴۰ را با وزیرمتن بولد رندر و توخالی/اندازه را assert می‌کند) → آرتیفکت `checks/speedometer-digits.png` و پیوست ریلیز.
10. **برچسب‌های شناور:** «ثبت سریع» و «© OpenStreetMap» روی کپسول تیره `#B3121019` با متن سفید (`labelCapsule()` در MainActivity).
11. **افقی ۱۰۲۴×۶۰۰:** دکمهٔ رانندگی `bottomMargin=128dp` (قبلاً ۹۲ و روی برچسب ثبت سریع می‌افتاد)؛ لوگو/attribution مپ‌لیبر بالای سرعت‌سنج؛ کارت تنظیمات داخل ScrollView و پهنای 560dp در افقی؛ روی API<30 `sideInset = max(systemWindowInsetLeft/Right)`.
12. **نقشهٔ ۳۱ استان:** `.github/workflows/build-provinces-mbtiles.yml` (جایگزین `build-provinces.yml` قدیمی که به `tools/build_provinces.py` ناموجود اشاره داشت و `tools/workflows/...`): prepare (cache روزانهٔ PBF ژئوفابریک) → matrix ۳۱ استان (osmium extract + `tools/build_mbtiles.py` z8–15 + بررسی لایه‌ها) → publish (manifest `provinces-manifest.json`: id، nameFa، bbox، sizeBytes، sha256، url، minzoom/maxzoom). workflow_dispatch برای فایلی که روی `main` نیست ثبت نمی‌شود ← trigger با push روی همین فایل. **GITHUB_TOKEN در این مخزن نتوانست ریلیز تازه بسازد (403)**؛ ریلیز را با PAT از API ساختم و «rerun failed jobs» زدم تا فقط بارگذاری کند. run 53066446895: ۳۱/۳۱ موفق، مجموع ≈ ۸۹۴٫۵MB (اصفهان ۷۴٫۵MB بزرگ‌ترین، ایلام ۹٫۶MB کوچک‌ترین). نمونهٔ قم دانلود، SHA و Range (206) بررسی و پیش‌نمایش دیده شد.
13. **صفحهٔ مدیریت:** `offline/OfflineMapsActivity.kt` (از تنظیمات)، `offline/ProvinceStore.kt` (manifest داخل APK در `assets/provinces-manifest.json` + تازه‌سازی از ریلیز، دانلود جریانی HttpURLConnection با Range و ۳ تلاش مجدد، `.part.sha` برای جلوگیری از ادامهٔ part نسخهٔ دیگر، SHA-256، rename اتمی، `installed.json`)، منطق خالص و تست‌شده در `core/Provinces.kt` (`ProvincesTest`). `StyleBuilder.build(extraSources=…)` برای هر استان منبع `prov-<id>` و کپی همهٔ لایه‌های base (`<layer>@<id>`) می‌سازد؛ `MainActivity.onResume` با `ProvinceStore.installedVersion` استایل را بازسازی می‌کند. دانلود سرویس پیش‌زمینه نیست (تا وقتی فرایند زنده است؛ بعداً ادامه).
14. نسخه 3.1.0 / 30100؛ CI اکنون نسخه را از Gradle می‌خواند، ریلیز `app-v<version>` را فقط اگر نباشد می‌سازد (اگر ریلیز دستی بدون APK باشد فقط upload)، و گواهی امضا را با SHA-256 کلید v3.0.0 (`1a6599f7…`) چک می‌کند.

## وضعیت / باقی‌مانده
(پس از هر push به‌روز می‌شود — بخش «آخرین وضعیت» پایین را ببین)

## آخرین وضعیت
- run 53067905073 (کامیت cbf529a) **سبز** و ریلیز `app-v3.1.0` خودکار منتشر شد: arm64-v8a ≈ ۲۸٫۶MB، armeabi-v7a ≈ ۲۵٫۵MB، universal ≈ ۳۷٫۱MB + `speedometer-digits.png` + `glyph-check-regular.png`. versionCode 30100، minSdk 27، گواهی `1a6599f7…` (همان v3.0.0 ← به‌روزرسانی مستقیم). runهای سبز قبلی: 53066742679 (۰ + برچسب‌ها)، 53067200936 (صفحهٔ استان‌ها).
- ریلیز `provinces-v2`: ۳۱ فایل .mbtiles + `provinces-manifest.json` (≈ ۸۹۴٫۵MB). اگر مرحلهٔ انتشار (هر کدام) با 403 شکست خورد: ریلیز را با PAT بساز و `rerun-failed-jobs` بزن (گردش‌کارها روی ریلیز موجود فقط upload می‌کنند).
- باقی‌مانده / پیشنهاد: تست واقعی روی Honor X9b و FYT توسط مالک؛ اسکرین‌شات خودکار Robolectric/امولاتور برای افقی 1024×600 API 27 هنوز ساخته نشده (فقط بازبینی کد)؛ دانلود پس‌زمینهٔ واقعی با WorkManager/سرویس پیش‌زمینه؛ با چند استانِ نصب‌شده تعداد لایه‌ها چندبرابر می‌شود (روی ۲ گیگ رم شاید کند) — راه بهتر: ادغام استان‌ها در یک منبع یا نمایش فقط استان‌های نزدیک.
