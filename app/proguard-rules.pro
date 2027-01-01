# قواعد نگه‌داری R8/ProGuard برای iran-nav
# توجه: در نسخهٔ ۲٫۰٫۱ `isMinifyEnabled = false` است و این فایل فعلاً روی APK اثری ندارد؛
# اگر در آینده minify روشن شد، این قواعد کلاس‌ها و متدهای JNI/MapLibre را حفظ می‌کنند.

# کل SDK جاوا و GeoJSON داخل AAR ماپ‌لیبر (کلاس‌هایی که از C++ با JNI صدا زده می‌شوند،
# از جمله callbackها، NativeMapView، ConnectivityReceiver و مدل‌های JSON)
-keep class org.maplibre.android.** { *; }
-keep class org.maplibre.geojson.** { *; }
-dontwarn org.maplibre.**

# همهٔ متدهای native و نام کلاس‌های دارای متد native
-keepclasseswithmembernames class * {
    native <methods>;
}

# فعالیت اصلی که از مانیفست صدا زده می‌شود
-keep class ir.mahdi.irannav.MainActivity { *; }

# کدهایی که به reflectively یا از طریق callbackهای فریم‌ورک صدا زده می‌شوند
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,Exceptions
