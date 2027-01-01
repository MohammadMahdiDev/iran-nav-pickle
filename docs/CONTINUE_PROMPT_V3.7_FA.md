ادامهٔ اپ ناوبری اندروید. مخزن عمومی MohammadMahdiDev/iran-nav-pickle، شاخهٔ v3-maplibre. اول docs/HANDOFF_V3.md را بخوان، مخصوصاً بخش ۳۵ (v3.6.0 تا v3.6.2). آخرین ریلیز: app-v3.6.2 (30602)، CI android-v3 اجرای #22 سبز.

وضعیت فعلی (انجام‌شده):
• سخنگوی زن رسمی (fem_*، Gemini TTS صدای Kore) پیش‌فرض است؛ زنجیره زن ← OsmAnd ← Piper ← TTS. بستهٔ صوتی ۱۵۸ کلیپ، ۸۷۷٬۵۵۹ بایت.
• تم‌های NOON_CLEAR «روز روشن» (پیش‌فرض) و NIGHT_DRIVE «شب رانندگی» در theme/Theme.kt با فیلدهای onAccent، card، divider، elevationDp.
• ui/ManeuverIconView.kt (Canvas)، بنر گرادیانی، bottom sheet مسیر/مکان/تنظیمات (attachSheet، sheetBg، liftBottomWidgets در MainActivity)، SearchPanel تازه، FAB ۵۶dp، هدف لمسی ≥۴۸dp.
• سرعت‌سنج فقط در حالت رانندگی یا حین مسیریابی (updateGaugeVisibility)؛ گوشی عمودی همیشه با نمای عادی باز می‌شود.

کار اصلی این دور: پیاده‌سازی طرح گرافیکی انتخاب‌شده.
• مالک چند ماکاپ فرستاده: docs/design/design-A.jpg «روز روشن مینیمال»، design-B.jpg «شب رانندگی نئون»، design-C.jpg «فیروزه و زر ایرانی»، design-D.jpg «بنفش شبانهٔ مات» (و designs-all.jpg کنار هم؛ کد ساخت در docs/design/mock.py). یک طرح دیگر هم ممکن است از Pickle همراه این پیام بیاید.
• خودت یکی را انتخاب کن یا ترکیبی بساز (مثلاً ۳ برای تم روز و ۲ برای تم شب)، دلیلش را در گزارش بگو، و همان را دقیق پیاده کن: رنگ‌های تم‌ها در Theme.kt (هر تم تازه باید در Themes.ALL باشد و StyleBuilderTest روی همه سبز بماند)، بنر (آیکن مانور، فاصلهٔ درشت، متن s.text بدون تغییر منطق)، چیپ «سپس …» زیر بنر برای مانور بعدی (متن از Instructions فعلی، بدون تغییر منطق دستورها)، سرعت‌سنج با تابلوی گرد محدودیت سرعت (سفید با حاشیهٔ قرمز) وقتی limitKmh > 0، FABهای گرد، bottom sheet با زمان درشت رنگی، مسافت و ساعت رسیدن، دکمهٔ اصلی پرشده و دکمهٔ «پایان» قرمز.
• اگر طرح تازه پیش‌فرض می‌شود، مثل v3.6.1 یک pref یک‌باره (مثلاً theme_v37_applied) بگذار تا تم تازه یک بار فعال شود.

پس از کار:
• نسخه را در app/build.gradle.kts به 30700 / 3.7.0 ببر، docs/RELEASE_NOTES_V3.7.0.md بنویس و HANDOFF را (بخش ۳۶) به‌روز کن. CI ریلیز app-v3.7.0 را با سه APK و voice/samples/*.ogg خودکار می‌سازد.

قواعد اجباری:
• بیلد و تست فقط در GitHub Actions؛ کار محلی کم؛ فقط انتهای لاگ‌های شکست‌خورده را بخوان. تا جای ممکن همه‌چیز روی GitHub (REST API) تا توکن کمتری مصرف شود.
• push فقط با python3 tools/push_api.py v3-maplibre (یا Git Data API: blob → tree با base_tree → commit → PATCH ref بدون force). force ممنوع. بعد از هر push شاخهٔ محلی را با origin همگام کن. وقتی job «voice» در حال کامیت است push نکن.
• به main و v2-maplibre دست نزن. کلیدهای امضا (RELEASE_KEYSTORE_*) را تغییر نده.
• minSdk 27 و سه خروجی arm64-v8a، armeabi-v7a و universal بمانند. فونت فقط وزیرمتن موجود.
• پیام کامیت‌ها فارسی. git add صریح. هیچ فایلی را حذف نکن. سند فقط با [skip ci].
• CI باید سبز باشد، حداکثر دو تلاش برای هر شکست. RouterTest، RouteTracker، StyleBuilderTest و تست‌های صدا سبز بمانند.
• رشد APK نسبت به 3.6.2 کمتر از ۱MB (3.6.2: arm64 38,401,382 B، v7a 35,245,696 B، universal 46,845,642 B).
• هیچ اسکرین‌شات تازه‌ای در CI یا آرتیفکت اضافه نکن؛ glyph-check-regular.png و speedometer-digits.png همان‌طور بمانند.
• html_url و لینک‌های دانلود فقط از پاسخ API. هرگز ادعای تست روی گوشی نکن.
• سراغ موارد دیگر نرو (سرویس پیش‌زمینه، چرخش صفحه، B1/B5/B8/B19).
• نزدیک پایان سهمیهٔ روزانه کار تازه شروع نکن؛ HANDOFF را به‌روز کن و پرامپت ادامه بده.

گزارش نهایی به فارسی: طرح انتخاب‌شده و دلیل، sha کامیت‌ها، شماره و وضعیت اجرای CI، html_url ریلیز، browser_download_url و اندازهٔ هر APK، رشد APK، تغییرات UI، کارهای انجام‌نشده، و جملهٔ «روی گوشی تست نشده».
