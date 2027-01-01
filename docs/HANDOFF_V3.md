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

## v3.1.1 (دور فعلی — گزارش مالک روی Honor X9b)
15. **A — کرش شروع:** `MainActivity.applySystemBarAppearance` قبل از `setContentView` صدا زده می‌شد (از `buildUi`) و `window.insetsController` روی اندروید ۱۵ NPE می‌داد. اکنون `window.peekDecorView()` چک می‌شود، از `decor.windowInsetsController` استفاده می‌شود، اگر دکور هنوز attach نشده `decor.post{}` و کل کار در `runCatching`؛ پرچم `uiAttached` پس از `setContentView`.
16. **B — زوم پایین خالی:** در `tools/build_mbtiles.py` minzoom ها پایین آمد: motorway/trunk 8، primary 9، secondary 10؛ city 7، town 9، village/suburb 11، borough 10؛ rail 10؛ river 10؛ آب >۱km² از 8؛ پارک/جنگل/کاربری >۱km² از 9. ساده‌سازی در z<11 با tol=1.0 و z11–12 با 0.5 (قبلاً 0 = بدون ساده‌سازی). در `StyleBuilder` پهنای راه‌ها از z7، casing، `highway-accent` از 9، `place-city` از 6، `place-area` از 10، `rail` از 10. گردش‌کار استان‌ها → تگ `provinces-v3`، manifest `version: 3`، assert «road در z9». `ProvinceStore` manifest را از `provinces-v3` می‌خواند (اگر نبود، manifest داخل APK)؛ چون sha تغییر می‌کند «به‌روزرسانی» نمایش داده می‌شود. دلیل «بریده‌بودن» تهران/البرز همان خالی‌بودن z8–10 بود (استخراج bbox-ی و هم‌پوشان است).
17. نسخه 3.1.1 / 30101، یادداشت `docs/RELEASE_NOTES_V3.1.1.md`.

## v3.2.0 (جستجوی آفلاین — فاز C)
18. `tools/build_search.py` (pyosmium): place/POI/خیابان‌های نام‌دار (name, name:fa, name:en, type, lat, lon, rank) → SQLite با `place` + `place_fts` (FTS4، tokenize=simple، docid=id)؛ خیابان‌ها در خانه‌های ~۱٫۵km یکتا. نرمال‌سازی فارسی یکسان در Python و `core/PersianText.kt` (ي/ى/ئ→ی، ك→ک، ة/ۀ→ه، أ/إ/آ→ا، ؤ→و، حذف اعراب/کشیده، ZWNJ→فاصله، ارقام→لاتین) با بردارهای تست مشترک در `PersianTextTest`. محلی روی OSM نمونه آزمایش شد.
19. CI: `android-v3.yml` نمایهٔ تهران را از همان PBF می‌سازد → `assets/maps/tehran-search.sqlite` (در cache کلید mbtiles). گردش‌کار جدید `.github/workflows/build-provinces-search.yml` (push روی خودش یا build_search.py): matrix ۳۱ استان → `<id>.search.sqlite` در ریلیز `provinces-v3` و افزودن `search:{fileName,url,sizeBytes,sha256}` به manifest همان ریلیز. **هشدار:** اجرای دوبارهٔ `build-provinces-mbtiles.yml` manifest را بدون search بازنویسی می‌کند ← بعدش search را هم دوباره اجرا کن (یا publish را طوری کن که search قبلی را نگه دارد).
20. اپ: `search/SearchIndex.kt` (کپی نمایهٔ تهران از assets، باز کردن فقط‌خواندنی همهٔ `*.search.sqlite`، MATCH پیشوندی، ۱۵۰ ردیف از هر فایل)، `search/SearchRank.kt` (تطابق کامل/پیشوند/اهمیت/فاصله، حذف تکراری، نام فارسی انواع)، `ui/SearchPanel.kt` (لمس کادر بالای نقشه؛ debounce ۲۶۰ms، نخ پس‌زمینه). انتخاب → پرواز zoom 16 و پین (منابع GeoJSON `pin` و `route` + لایه‌های `pin-*`/`route-*` در StyleBuilder)، کارت پایین با «مسیریابی به اینجا» که **فعلاً** `geo:` intent است (فاز D جایگزینش کند: `MainActivity.routeTo`). `ProvinceEntry.searchUrl/searchSha256/searchSize` و `ProvinceStore.downloadSearch` پس از نصب نقشه (شکستش نصب را خراب نمی‌کند؛ حذف استان نمایه را هم پاک می‌کند). manifest داخل APK = provinces-v3 (بدون search؛ اپ از ریلیز تازه می‌کند).
21. نسخه 3.2.0 / 30200، `docs/RELEASE_NOTES_V3.2.0.md`.

## آخرین وضعیت
- v3.1.1: run 53085468822 سبز (کامیت b7e0057) → ریلیز `app-v3.1.1` (arm64 ≈ ۲۸٫۶MB، v7a ≈ ۲۵٫۴MB، universal ≈ ۳۷٫۰MB). provinces-v3: run 53085468843 سبز، ۳۱ mbtiles + manifest (≈ ۹۱۲MB؛ ایلام ۹MB تا اصفهان ۷۵MB). ریلیز provinces-v3 را پیشاپیش با PAT ساختم (مشکل 403).
- کامیت فاز C push شد؛ باید `android-v3` (ریلیز app-v3.2.0) و `build-provinces-search` سبز شوند — اگر نشد، لاگ را بخوان و اصلاح کن.
- **باقی‌مانده:**
  - **D — مسیریابی کامل آفلاین** (اولویت بعدی): پیشنهاد سبک برای armeabi-v7a/۲ گیگ: در CI از PBF هر استان گراف راه (گره‌ها + یال‌های فشرده با طول، کلاس، یک‌طرفه، maxspeed، نام) را در فایل دودویی `<id>.graph` بساز و در manifest (`graph:{…}`) بگذار؛ در اپ A* دوطرفه در Kotlin (ماشین؛ پیاده با نادیده‌گرفتن یک‌طرفه و مجاز کردن footway)، خط مسیر روی منبع `route`، فاصله/زمان، دستورهای فارسی از تغییر زاویه/نام خیابان، TextToSpeech فارسی اگر موجود، مسیریابی مجدد وقتی >۴۰m از مسیر دور شد. GraphHopper هم ممکن است ولی حجم/رم بیشتر. تست واحد برای A* و تولید دستورها.
  - تست واقعی توسط مالک؛ WorkManager برای دانلود؛ ادغام منابع استانی برای رم کم؛ در حالت افقی (همیشه رانندگی) دوربین ممکن است پس از انتخاب نتیجه دوباره دنبال کاربر برود.
