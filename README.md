# مسیریاب آفلاین ایران — نسخهٔ ۲٫۰٫۱ (MapLibre Native + کاشی‌های برداری واقعی)

نسخهٔ ۲ مسیریاب آفلاین ایران از پایه با **موتور واقعی `MapLibre Native Android` (OpenGL ES)** و
**کاشی‌های برداری استاندارد MBTiles (Mapbox Vector Tile v2)** ساخته شده است؛ خبری از رندرر دستی
`Canvas` یا ماکاپ HTML ساختگی نیست. نقشه کاملاً آفلاین از APK خوانده می‌شود.

| | |
|---|---|
| بستهٔ برنامه | `ir.mahdi.irannav` |
| نسخه | `versionName = 2.0.1` · `versionCode = 20001` (نصب روی ۲٫۰٫۰ و نسخهٔ ۱ بدون حذف) |
| کمینهٔ اندروید | `minSdk = 27` (اندروید ۸٫۱) · `targetSdk = 34` · `compileSdk = 35` |
| پردازنده‌ها | `arm64-v8a` (Honor X9b) و `armeabi-v7a` (مانیتور خودرو FYT UIS8141E) |
| موتور نقشه | `org.maplibre.gl:android-sdk:11.11.0` |
| دادهٔ نمونهٔ همراه APK | `assets/maps/tehran-sample.mbtiles` — ۱٬۷۲۹ کاشی، زوم ۱۰ تا ۱۶، ۹٫۹۵ مگابایت |

---

## نمای کلی تصویری

پیش‌نمایش‌های زیر **از خود دادهٔ `.mbtiles` داخل APK** (رمزگشایی مستقیم کاشی‌های MVT و رنگ‌آمیزی با پالت
تم پیش‌فرض «شبانهٔ اُپال») ساخته شده‌اند؛ یعنی هر خط، بلوک، پارک و برچسب فارسی که می‌بینید واقعاً در
فایل کاشی وجود دارد:

- `docs/previews/mbtiles-khavaran-z15.5.png` — محدودهٔ **بزرگراه محلاتی / خاوران / مینای شمالی و جنوبی / آیت‌الله سعیدی** (همان محدودهٔ اسکرین‌شات‌های کاربر) — زوم ۱۵٫۵
- `docs/previews/mbtiles-tehran-z14.png` — نمای کلی تهران مرکزی-شرقی — زوم ۱۴٫۲

> این پیش‌نمایش‌ها با `tools/preview_mbtiles.py` از محتوای واقعی SQLite ساخته می‌شوند و جای تست
> رندر GPU روی گوشی را نمی‌گیرند (پایین‌تر، بخش «محدودیت‌ها» را بخوانید).

---

## معماری

```
iran-nav-v2/
├─ app/src/main/
│  ├─ AndroidManifest.xml            مجوزها: FINE/COARSE_LOCATION + INTERNET + ACCESS_NETWORK_STATE
│  ├─ assets/
│  │  ├─ maps/tehran-sample.mbtiles  کاشی‌های برداری واقعی (MVT v2 در SQLite)
│  │  ├─ glyphs/Vazirmatn-Regular/   گلیف‌پک PBF آفلاین (۲۴px SDF، همان الگوریتم fontnik)
│  │  ├─ glyphs/Vazirmatn-Bold/      شامل ۱۴۱ گلیف اشکال نمایشی عربی FE70–FEFF برای اتصال حروف
│  │  └─ sprites/sprite.{json,png}   آیکن‌های وکتور دوربین، دست‌انداز، نقاط شاخص (+@2x)
│  └─ java/ir/mahdi/irannav/
│     ├─ MainActivity.kt             MapView، HUD شیشه‌ای، دوربین ۲بعدی/۳بعدی، GPS، هشدارها
│     ├─ MapAssets.kt                نصب MBTiles/گلیف/اسپرایت از APK به filesDir و خواندن متادیتا
│     ├─ theme/Theme.kt              ۳ تم کامل (شبانهٔ اُپال، دودی-بنفش کهربایی، روزانهٔ مروارید)
│     ├─ theme/StyleBuilder.kt       ساخت استایل MapLibre v8 با ۴۳ لایه از روی پالت تم
│     ├─ ui/SpeedometerView.kt       سرعت‌سنج دایره‌ای شیشه‌ای با ارقام فارسی وزیرمتن
│     └─ core/                       PersianFormat، SpeedSmoother، ManualPointStore، Geo، Json
├─ tools/
│  ├─ build_mbtiles.py               خط تولید MVT/MBTiles از PBF (pyosmium + mapbox-vector-tile)
│  ├─ build_glyphs.py                ساخت گلیف‌پک PBF از TTF (FreeType + SDF، بدون اینترنت)
│  ├─ build_sprites.py               ساخت اسپرایت‌شیت MapLibre با Pillow
│  └─ preview_mbtiles.py             پیش‌نمایش تصویری از محتوای واقعی .mbtiles
├─ data/provinces.json               bbox ۳۱ استان (برای گردش‌کار ساخت کاشی استان‌ها)
└─ tools/workflows/build-provinces-mbtiles.yml   گردش‌کار GitHub Actions ساخت خودکار MBTiles همهٔ استان‌ها
```

### استایل MapLibre (`theme/StyleBuilder.kt`)

- **`fill`** — پس‌زمینه، پهنه‌های شهری (`landuse`)، پارک‌ها و فضای سبز (`park`)، پهنه‌های آبی (`water`)
- **`fill-extrusion`** — ساختمان‌های سه‌بعدی با `render_height` واقعی (از `height` یا `building:levels`؛
  در نبود برچسب، ارتفاع پیش‌فرض کوچکِ ۳٫۶ تا ۵٫۷ متری) و گرادیان عمودی + رنگ‌بندی سه‌پله‌ای ارتفاع
- **`line`** — شبکهٔ راه **دوپاسه** (حاشیهٔ تیرهٔ `road-casing-*` + بدنهٔ `road-fill-*`) برای ۱۱ کلاس راه،
  همه با `line-cap: round` و `line-join: round`؛ **هیچ خط‌چینی روی کوچه‌ها نیست**
  (`line-dasharray` فقط روی ریل). خط گرم کهربایی (`highway-accent`) روی بزرگراه‌ها و شاهراه‌ها
- **`symbol`** — برچسب خیابان‌ها با `symbol-placement: line`، `text-allow-overlap: false` و
  `text-rotation-alignment: map` (تداخل را خود MapLibre حل می‌کند)، نام محله/شهر، آیکن و نام نقاط شاخص،
  آیکن وکتور دوربین سرعت و دست‌انداز، و نقاط «ثبت سریع» کاربر
- **`circle`** — نشان موقعیت کاربر (هالهٔ نرم + مرکز سفید با حلقهٔ کهربایی) و دایرهٔ دقت GPS
- برچسب‌های فارسی با فونت `Vazirmatn-Regular/Bold` از **گلیف‌پک آفلاین** رندر می‌شوند. MapLibre Native
  خودش شکل‌دهی عربی/فارسی را انجام می‌دهد
  ([`applyArabicShaping` در `symbol_layout.cpp`](https://github.com/maplibre/maplibre-native/blob/main/src/mln/layout/symbol_layout.cpp))
  و گلیف را با کدپوینت اشکال نمایشی `U+FE70..U+FEFF` می‌خواهد؛ برای همین `tools/build_glyphs.py`
  همهٔ بازه‌های ۲۵۶تایی فونت وزیرمتن (از جمله ۶۵۰۲۴–۶۵۲۷۹ که ۱۴۱ گلیف نمایشی دارد) را با همان
  الگوریتم SDF فونت‌نیک (اندازهٔ ۲۴، حاشیهٔ ۳، `cutoff=0.25`) تولید می‌کند.

### دوربین هوشمند ۲بعدی / ۳بعدی

- **حالت مرور (پیش‌فرض گوشی):** دوربین کامل **۲بعدی از بالا** (`tilt = 0°`، `bearing = 0°`)؛ حرکت، زوم و
  چرخش آزاد کاربر فعال است.
- **حالت رانندگی / سه‌بعدی:** با دکمهٔ «حالت رانندگی» (پایین صفحه) یا دکمهٔ لایهٔ سه‌بعدی بالای صفحه،
  انیمیشن نرم `animateCamera` به `tilt = 52°`، چرخش با جهت حرکت (`bearing`) و زوم ~۱۶٫۳؛ سپس هر
  ثانیه/هر قفل GPS با سرعت‌سنج هم‌گام می‌شود. در این حالت `fill-extrusion` ساختمان‌ها حجم سه‌بعدی
  می‌گیرند.
- **چیدمان افقی خودرو (۱۰۲۴×۶۰۰):** به‌صورت پیش‌فرض سه‌بعدی/رانندگی است؛ دکمه‌های لمسی درشت کنار
  (حالت رانندگی ۱۹۰×۵۸dp)، سرعت‌سنج ۱۴۶dp، بنر هشدار درشت‌تر و متن خیابان بزرگ‌تر.

### تم‌ها (قابل تغییر از تنظیمات)

آیکن چرخ‌دندهٔ بالا-چپ → «تنظیمات و تم نقشه». انتخاب هر تم، استایل MapLibre را بلافاصله بازسازی می‌کند
(رنگ‌های HUD هم هم‌زمان عوض می‌شوند) و در `SharedPreferences` ذخیره می‌شود.

1. **شبانهٔ اُپال** (پیش‌فرض) — سرمه‌ای-بنفش عمیق `#12101A`، بلوک‌ها `#1B1827`، ساختمان‌ها از `#2C2540`
   تا `#493C66`، پارک‌ها سبز-فیروزه‌ای `#143A33`، آب `#112A44`، بزرگراه‌ها `#6D5B92` با خط کهربایی
   `#D9944E`، برچسب‌ها کرم گرم `#F3EDE4` با هالهٔ `#120E19`، تأکید کهربایی `#F2AE52`، خطر مرجانی `#E05A5A`.
2. **دودی-بنفش و کهربایی** — همان پالت اولیهٔ درخواستی (`#17151E`، `#1F1B29`، `#2B2438`، `#1A3430`،
   `#15243A`، بزرگراه `#463957` + `#C98C47`).
3. **روزانهٔ مروارید** — تم روشن کاغذی-ماسه‌ای برای روز (بزرگراه‌های ماسه‌ای، پارک‌های سبز تازه،
   برچسب‌های بنفش تیره روی هالهٔ سفید).

### اجزای رابط کاربری

- **بالای صفحه:** قرص شیشه‌ای «نام خیابان فعلی» (با `queryRenderedFeatures` روی لایه‌های راه؛ اگر GPS
  نباشد مرکز نقشه) + دو دکمهٔ گرد کوچک: سه‌بعدی/دوبعدی و تنظیمات.
- **پایین صفحه:** سرعت‌سنج جمع‌وجور دایره‌ای (عدد درشت وزیرمتن با ارقام فارسی، کمان کهربایی، کپشن
  «محدودیت ۶۰» وقتی `maxspeed` راه در دست است، و «در انتظار ماهواره» پیش از قفل GPS)، دکمهٔ قرصی
  «حالت رانندگی/نمای دوبعدی»، دکمهٔ گرد کهربایی «ثبت سریع» (انتخاب دوربین سرعت یا دست‌انداز → ذخیره
  محلی در `manual_points.json` و نمایش فوری روی نقشه و هشدارها).
- **بنر هشدار:** «دوربین سرعت در ۳۲۰ متری · محدودیت ۶۰» / «دست‌انداز در ۱۸۰ متری» — از نقاط ثبت‌شدهٔ
  کاربر و همچنین `speed_camera`/`traffic_calming` کاشی‌ها (فیلتر «جلو بودن» با جهت حرکت وقتی سرعت
  بالای ۵km/h است).
- **WindowInsets:** لبه‌به‌لبه (`setDecorFitsSystemWindows(false)` روی API 30+ و پرچم‌های قدیمی روی
  27–29)؛ فاصلهٔ امن پایین/بالا/بریدگی صفحه با `setOnApplyWindowInsetsListener` خوانده و به
  margin همهٔ اجزا اعمال می‌شود تا هیچ دکمه‌ای مثل قفل ماهواره نصفه بریده نشود.
- اعتبار داده: «© OpenStreetMap» ریز پایین صفحه؛ داده‌ها از Geofabrik ایران با مجوز ODbL.

---

## دادهٔ کاشی نمونه (ساخته‌شده در این محیط)

`assets/maps/tehran-sample.mbtiles` با اجرای واقعی خط تولید روی فایل ۲۳۱ مگابایتی
`iran-latest.osm.pbf` (Geofabrik، اسنپ‌شات ۲۰۲۶-۱۲-۳۰) ساخته شد:

```bash
python3 tools/build_mbtiles.py --pbf iran-latest.osm.pbf \
  --bbox 51.30,35.665,51.49,35.79 \
  --out app/src/main/assets/maps/tehran-sample.mbtiles \
  --minzoom 10 --maxzoom 16 --name "تهران — مرکز و شرق"
```

نتیجهٔ واقعی این اجرا (۷۴ ثانیه استخراج + ۱۵ ثانیه کاشی‌بندی):

- **۱٬۷۲۹ کاشی** در زوم ۱۰ تا ۱۶ · **۹٫۹۵ مگابایت** روی دیسک (۸٫۸۶ مگابایت gzip)
- **۲۷٬۷۲۸ ساختمان** (ردپای واقعی با `render_height`)، **۵۹٬۸۶۷ راه**، **۴٬۳۸۱ پارک/فضای سبز**،
  **۱٬۷۰۷ پهنهٔ شهری**، **۳۳۱ پهنهٔ آبی**، **۲۶۸ جوی**، **۷۶ ریل**، **۲۸۶ نام محله/شهر**،
  **۱۵٬۱۹۴ نقطهٔ شاخص نام‌دار**، **۲۳۱ دوربین سرعت** و **۱۷۹ دست‌انداز**
- محدوده: تهران مرکزی-شرقی شامل **بزرگراه محلاتی، خاوران، مینای شمالی/جنوبی، بزرگراه آیت‌الله سعیدی،
  ولیعصر، آزادی، امام علی، انقلاب** و حومهٔ نزدیک — همان محدودهٔ اسکرین‌شات‌های کاربر
- بازبینی روی خود فایل: نام‌های «خاوران»، «بزرگراه محلاتی»، «بزرگراه آیت الله سعیدی»، «دهنوی»،
  «مینای شمالی/جنوبی» و صدها نام فارسی دیگر در کاشی‌های z16 رمزگشایی شدند و پیش‌نمایش تصویری بالا از
  همان کاشی‌ها ساخته شد (ساختمان‌ها، کوچه‌ها، پارک‌ها و برچسب‌های فارسی متصل).

### لایه‌های داخل MBTiles

| لایه | نوع | ویژگی‌ها |
|---|---|---|
| `landuse` | polygon | `class` = residential/commercial/retail/industrial/education/hospital/institutional/military/construction/cemetery/farmland/green/forest/grass/park/religious |
| `park` | polygon | `class` = park/garden/forest/grass/pitch/golf/wetland/cemetery/green |
| `water` | polygon | `class` |
| `waterway` | line | `class` = river/stream، `name` |
| `building` | polygon | `render_height`، `render_min_height` (متر، صحیح) |
| `road` | line | `class` = motorway/trunk/primary/secondary/tertiary/residential/living/pedestrian/service/track/path، `name`, `ref`, `oneway`, `bridge`, `tunnel`, `ramp`, `maxspeed`, `roundabout` |
| `rail` | line | `class` = rail/transit |
| `place` | point | `class` = city/town/village/suburb/borough/quarter/neighbourhood/hamlet، `name` |
| `poi` | point | `class` از fuel/hospital/pharmacy/mosque/restaurant/cafe/school/university/bank/supermarket/shop/metro/bus/park/hotel/attraction/museum/sport/taxi/police/...، `name` |
| `traffic_calming` | point | `kind` = bump/table/cushion/chicane/other |
| `speed_camera` | point | `kind=camera`، `maxspeed` |

فایل‌های PB و کاشی‌ها استانداردند: Protobuf MVT v2 (`extent=4096`، حلقه‌های بیرونی ساعتگرد و
حفره‌ها پادساعتگرد در دستگاه کاشی، gzip) داخل جدول `tiles` با TMS row و متادیتای `metadata`
(`format=pbf`، `bounds`، `center`، `minzoom/maxzoom`، `json.vector_layers`).

### ابزارهای خط تولید (همه آفلاین، بدون Node/Docker)

- `tools/build_mbtiles.py` — pyosmium (خواندن PBF ایران و کش نودهای bbox) + shapely (برش و ساده‌سازی هر
  کاشی) + انکودر Protobuf MVT نوشته‌شده در همین فایل (بدون وابستگی به tippecanoe/planetiler که در این
  محیط نصب نبودند). مولتی‌پالیگون‌های `relation` (پارک/آب/ساختمان) از عضوهای راه مونتاژ می‌شوند.
- `tools/build_glyphs.py` — FreeType + SDF (NumPy/SciPy/Pillow)؛ ۱۴ فایل بازه در هر وزن، ۷۲۰ کیلوبایت.
- `tools/build_sprites.py` — ۲۵ آیکن ۴۸px (۱x و ۲x) شامل `speed_camera`، `hazard`، `manual_camera`،
  `manual_hazard` و ۲۱ آیکن POI.
- `tools/preview_mbtiles.py` — رمزگشایی MVT با `mapbox-vector-tile` و رسم PNG برای بازبینی محلی.

---

## گردش‌کار گیت‌هاب برای همهٔ ۳۱ استان

`tools/workflows/build-provinces-mbtiles.yml` (برای فعال شدن باید در مخزن به `.github/workflows/build-provinces-mbtiles.yml` کپی شود؛ توکن ربات این اجرا مجوز ثبت فایل گردش‌کار در `.github/workflows` را نداشت، هرچند فایل روی دیسک همین محیط در `.github/workflows/` هم هست). گردش‌کار فقط `workflow_dispatch` دارد:

- ورودی‌ها: `province` (`all` یا مثل `tehran,qom`)، `minzoom` (۹)، `maxzoom` (۱۵ یا ۱۶)،
  `publish_release` (بولین)
- مراحل: نصب `osmium-tool` و `osmium`/`mapbox-vector-tile`/`shapely` → دانلود/کش `iran-latest.osm.pbf`
  → برای هر استان `osmium extract --strategy complete_ways --bbox ...` و سپس اجرای
  `python3 tools/build_mbtiles.py` → ساخت کاتالوگ `data/mbtiles_manifest.json` (SHA-256، حجم، bbox)
  → آپلود artifact → در صورت `all` + `publish_release` انتشار ریلیز `provinces-v2-mbtiles` و کامیت کاتالوگ.
- **این گردش‌کار در این اجرا روی گیت‌هاب اجرا نشده است** (فقط فایل آن نوشته و از نظر ساختار بررسی شد)؛
  bbox استان‌ها از `data/provinces.json` خوانده می‌شود.

اجرای دستی محلی:

```bash
python3 -m pip install osmium mapbox-vector-tile shapely
python3 tools/build_mbtiles.py --pbf iran-latest.osm.pbf --bbox 51.30,35.665,51.49,35.79 \
  --out app/src/main/assets/maps/tehran-sample.mbtiles --minzoom 10 --maxzoom 16 --name "تهران"
```

---

## ساخت، تست و اعتبارسنجی

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:testReleaseUnitTest :app:assembleRelease
cp app/build/outputs/apk/release/app-release.apk build/iran-nav-v2.0.1.apk
```

نتیجهٔ اجرای واقعی در این محیط:

- **تست‌های JUnit:** همه موفق — `StyleBuilderTest` برای هر سه تم استایل MapLibre را می‌سازد و صحت
  ساختاری ۴۳ لایه و عبارت‌های `interpolate`/`match`/`get`، وجود `fill-extrusion`، `line-cap: round`،
  `symbol-placement: line` و نبود `line-dasharray` روی خیابان‌ها را بررسی می‌کند؛ به‌علاوه تست ارقام
  فارسی و ماندگاری «ثبت سریع».
- **APK:** `ir.mahdi.irannav` · `versionCode=20001` · `versionName=2.0.1` · `minSdk=27` · `targetSdk=34`
  · امضاشده با کلید debug (APK Signature Scheme v2) · شامل فقط `libmaplibre.so` برای
  `arm64-v8a` (≈۱۱٫۶MB) و `armeabi-v7a` (≈۸٫۴MB) · **حجم ≈ ۳۳ مگابایت** (شامل MBTiles نمونه، گلیف‌پک و اسپرایت).
- **مجوزها:** `ACCESS_FINE_LOCATION`، `ACCESS_COARSE_LOCATION`، `INTERNET`، `ACCESS_NETWORK_STATE`
  (این آخری مجوز عادی و بدون تأیید کاربر است و **باید** بماند؛ MapLibre 11.x هنگام ساخت سطح نقشه
  `ConnectivityManager.getActiveNetworkInfo()` را صدا می‌زند و بدون آن در اندروید ۱۱+ کرش می‌کند — ریشهٔ
  فورس‌کلوز ۲٫۰٫۰ همین بود). `ACCESS_WIFI_STATE`/`WAKE_LOCK` همچنان با `tools:node="remove"` حذف‌اند؛
  مجوز داخلی `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` از کتابخانهٔ androidx باقی می‌ماند که به کاربر مربوط نیست).

---

## تغییرات ۲٫۰٫۱ (رفع فورس‌کلوز لحظهٔ باز شدن)

- **ریشهٔ کرش ۲٫۰٫۰:** در مانیفست نسخهٔ قبل، مجوز `ACCESS_NETWORK_STATE` با `tools:node="remove"` حذف شده بود.
  MapLibre 11.11.0 در اولین ساخته‌شدن سطح نقشه (`MapView.initializeMap` → `MapLibre.isConnected()` →
  `ConnectivityReceiver.isNetworkActive()` → `ConnectivityManager.getActiveNetworkInfo()`) این مجوز را لازم دارد؛
  بدون آن اندروید ۱۱+ `SecurityException` («Neither user … nor current process has
  android.permission.ACCESS_NETWORK_STATE») می‌اندازد و برنامه همان لحظهٔ باز شدن بسته می‌شد.
  در ۲٫۰٫۱ مجوز برگردانده شد (بدون درخواست تأیید از کاربر؛ مجوز در زمان نصب اعطا می‌شود).
- **CrashLogger آفلاین:** هندلر سراسری `CrashLogger.install()` در ابتدای `MainActivity.onCreate` نصب می‌شود؛
  هر خطای مدیریت‌نشده (ریس اصلی یا هر ریس دیگر) با زمان، نسخه، دستگاه و stack trace کامل در
  `filesDir/last_crash.txt` ذخیره می‌شود و در اجرای بعدی، **قبل از کپی دارایی‌ها و راه‌اندازی سنگین MapLibre**،
  دیالوگ قابل‌کپی «گزارش خطای قبلی» (با دکمهٔ کپی) نمایش داده می‌شود. پس از نمایش، فایل به
  `last_crash_viewed.txt` منتقل می‌شود تا دیالوگ تکرار نشود.
- **LocationListener سازگار با اندروید ۸–۱۰:** به‌جای لامبدای Kotlin، کلاس بی‌نام هر چهار متد
  `LocationListener` (`onLocationChanged`, `onStatusChanged`, `onProviderEnabled`, `onProviderDisabled`) را
  پیاده‌سازی می‌کند تا روی API 27–29 خطای `AbstractMethodError` رخ ندهد.
- **قواعد ProGuard آماده:** فایل `app/proguard-rules.pro` با قواعد `-keep` برای `org.maplibre.android.**`،
  `org.maplibre.geojson.**`، متدهای native و `MainActivity` اضافه شد. R8 همچنان خاموش است
  (`isMinifyEnabled = false`) تا کلاس‌های JNI دست‌نخورده بمانند.
- **تست‌های جدید:** `CrashLoggerTest` (صحت متن گزارش خطا + پاسبانی رگرسیونی مانیفست برای ماندن
  `ACCESS_NETWORK_STATE` و حذف‌نشدنش با `tools:node="remove"`).

---

## محدودیت‌ها و چیزهایی که آزمایش نشده‌اند (صادقانه)

- **روی هیچ گوشی یا شبیه‌ساز واقعی اجرا و تست نشده است.** در این محیط دستگاه اندرویدی/امولاتور با
  GPU در دسترس نبود؛ بنابراین رندر واقعی OpenGL، لمس/چرخش، قفل GPS، سرعت‌سنج زنده و چیدمان نهایی
  روی Honor X9b یا مانیتور خودرو باید توسط کاربر آزمایش شود.
- **بازبینی تصویری فقط از خود دادهٔ MVT** (با `tools/preview_mbtiles.py`) انجام شد؛ ظاهر نهایی
  استایل در MapLibre Native (ضخامت واقعی خطوط، halo برچسب‌ها، fill-extrusion، برش viewport و رفتار
  برخورد برچسب‌ها) روی GPU دیده نشد. ساختار استایل و تطابق نام گلیف‌ها/اسپرایت‌ها/URLها به‌صورت
  ایستا بررسی شد.
- **پوشش ساختمان‌ها در OSM تهران ناکامل است**؛ در محله‌های مرکزی و شرق تهران نسبت به اسکرین‌شات‌های
  گوگل‌مپ/نشان خلوت‌تر است، چون فقط دادهٔ واقعی OSM ترسیم شده و چیزی اضافه نشده است.
- **در این نسخه پنل دانلود استان‌ها در برنامه نیست**؛ فقط بستهٔ نمونهٔ تهران داخل APK است و کارکرد
  کامل آفلاین در همان محدوده دیده می‌شود. گردش‌کار ساخت MBTiles بقیهٔ استان‌ها آماده است ولی اجرا
  نشده و UI دانلود/تعویض بسته در نسخهٔ بعدی اضافه می‌شود.
- مسیریابی نوبت‌به‌نوبت و جستجو هنوز پیاده نشده‌اند (در نقشهٔ راه نسخهٔ بعد).


---

## سخنگوی فارسی آفلاین (v3.5.0)

- فهرست عبارت‌ها: `voice/phrases.tsv` (شناسهٔ انگلیسی ⇥ متن فارسی؛ ۵۵ کلیپ: فاصله‌ها، مانورها، خروجی‌های ۱ تا ۸ میدان، هشدارها، محدودیت سرعت ۳۰ تا ۱۲۰).
- ساخت: `tools/build_voice.py` فقط در CI (job `voice` در `.github/workflows/android-v3.yml`): Piper → بریدن سکوت → `loudnorm` (‎-16 LUFS) → Opus در ‎.ogg (mono، 28kbps) → `app/src/main/assets/voice/*.ogg` + `manifest.json` (id، file، durationMs). اگر `sourceHash` در manifest با `phrases.tsv` + اسکریپت یکی باشد دوباره ساخته نمی‌شود؛ خروجی یک بار توسط CI کامیت می‌شود و ساخت APK به Piper وابسته نیست.
- **صدا و مجوز:** Piper voice `fa_IR-amir-medium` از [rhasspy/piper-voices](https://huggingface.co/rhasspy/piper-voices/tree/main/fa/fa_IR/amir/medium) — طبق MODEL_CARD: دادهٔ آموزشی datacula.com/tts-databases با مجوز **CC0**، fine-tune از مدل پایهٔ rdh (CC0). صدای `fa_IR-gyro-medium` بررسی شد ولی مجوزش در MODEL_CARD فقط «See URL» است، پس استفاده نشد. خود Piper (`piper-tts`، GPL-3.0-or-later) فقط ابزار ساخت در CI است و در APK نیست.
- **v3.6.0 — صدای انسانی پیش‌فرض:** کلیپ‌های ضبط‌شدهٔ فارسی OsmAnd ([OsmAnd-resources/voice/fa/voice](https://github.com/osmandapp/OsmAnd-resources/tree/c5bf3234fbc301dd9193ed27aae80e1ff00ef28f/voice/fa/voice)، commit ثابت `c5bf3234…`؛ اصل «reza» ۲۰۱۴، به‌روزرسانی Muhammad Hussein Ammari ۲۰۲۰) با مجوز **GPLv3** — در CI با `atempo=1.5` تند، سکوت‌بری و loudnorm و Opus می‌شوند (`voice/osmand.tsv`، شناسه‌های `osm_*`) و جمله‌ها به ترتیب `voice/fa/fa_tts.js` کنار هم چیده می‌شوند. اعلامیهٔ مجوز: `app/src/main/assets/voice/LICENSE-osmand-fa.txt`. **توجه:** گنجاندن صدای GPLv3 در APK ممکن است لازم کند خود اپ با GPL سازگار باشد؛ این تصمیم با مالک است و فایل LICENSE به مخزن اضافه نشده است. Piper amir (CC0) برای عبارت‌هایی که OsmAnd ندارد و به‌عنوان حالت «مصنوعی» می‌ماند.
- **v3.6.0 — سخنگوی زن (پیش‌فرض):** صدای زنانهٔ رسمی پروژه در `voice/source/female-v2/` (۵۵ فایل mp3، ۴۴٫۱kHz mono، نام هر فایل = شناسهٔ `voice/phrases.tsv`) که صاحب پروژه با **Gemini TTS (صدای Kore)** ساخته است. در CI بدون تغییر سرعت سکوت‌بری، loudnorm (‎-16 LUFS) و Opus mono 28k می‌شود (`fem_<id>.ogg`) و جمله‌ها به همان ترتیب phrases.tsv (فاصله + مانور) ساخته می‌شوند. تنظیمات: «سخنگوی زن (پیش‌فرض)»، «سخنگوی مرد (OsmAnd)»، «صدای گوشی»، «بی‌صدا»؛ Piper از تنظیمات حذف شد ولی جایگزین می‌ماند (زن ← OsmAnd ← Piper ← TTS گوشی). نمونه: `voice/samples/sample-female-v2.ogg`.
- جایگزینی با صدای ضبط‌شدهٔ انسانی: فقط فایل‌های هم‌نام `app/src/main/assets/voice/<id>.ogg` را عوض کنید (Opus/ogg، mono). اپ پس از هر نصب/به‌روزرسانی APK فایل‌ها را دوباره در `filesDir/voice` کپی می‌کند، پس تغییر manifest لازم نیست.
- پخش: `voice/VoicePrompter.kt` (MediaPlayer با setNextMediaPlayer، USAGE_ASSISTANCE_NAVIGATION_GUIDANCE، AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) و منطق خالص `voice/VoiceSequencer.kt` (Cue → کلیپ‌ها، صف اولویت‌دار با حذف تکرار ۱۰ ثانیه).
