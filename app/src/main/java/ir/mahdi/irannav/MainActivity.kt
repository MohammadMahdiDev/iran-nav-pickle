package ir.mahdi.irannav

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.speech.tts.TextToSpeech
import java.util.Locale
import org.maplibre.android.geometry.LatLngBounds
import ir.mahdi.irannav.route.Maneuver
import ir.mahdi.irannav.nav.NavService
import ir.mahdi.irannav.route.NavEngine
import ir.mahdi.irannav.route.RouteTracker
import ir.mahdi.irannav.route.SpeechCue
import ir.mahdi.irannav.voice.VoicePrompter
import ir.mahdi.irannav.route.TravelMode
import ir.mahdi.irannav.route.Instructions
import ir.mahdi.irannav.search.SearchHistory
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.OnMapReadyCallback
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import ir.mahdi.irannav.search.PlaceHit
import ir.mahdi.irannav.search.SearchIndex
import ir.mahdi.irannav.search.SearchRank
import ir.mahdi.irannav.ui.ManeuverIconView
import ir.mahdi.irannav.ui.SearchPanel
import org.maplibre.geojson.Feature
import ir.mahdi.irannav.core.Geo
import ir.mahdi.irannav.offline.OfflineMapsActivity
import ir.mahdi.irannav.offline.ProvinceStore
import ir.mahdi.irannav.core.MANUAL_KIND_CAMERA
import ir.mahdi.irannav.core.MANUAL_KIND_HAZARD
import ir.mahdi.irannav.core.ManualPoint
import ir.mahdi.irannav.core.ManualPointStore
import ir.mahdi.irannav.core.PersianFormat
import ir.mahdi.irannav.core.SpeedSmoother
import ir.mahdi.irannav.theme.MapTheme
import ir.mahdi.irannav.theme.StyleBuilder
import ir.mahdi.irannav.theme.Themes
import ir.mahdi.irannav.ui.SpeedometerView
import java.io.File
import kotlin.math.roundToInt

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var assets: MapAssets
    private lateinit var manualStore: ManualPointStore
    private var mapInfo: MapAssets.MapInfo? = null
    private var styleProvincesVersion = -1

    private lateinit var mapView: MapView
    private var map: MapLibreMap? = null
    private var style: Style? = null
    private var styleLoaded = false

    private var theme: MapTheme = Themes.LAPIS_GOLD
    private var drivingMode = false
    private var landscape = false

    private val smoother = SpeedSmoother()
    private var lastLocation: Location? = null
    private var hasFix = false
    private var headingDeg = 0.0
    private var speedKmh = 0.0
    private var currentLimit = 0
    private var currentStreet = ""
    private var locationListening = false
    private var lastFollowMs = 0L

    // —— ویوها
    private lateinit var root: FrameLayout
    private lateinit var overlay: FrameLayout
    private lateinit var topBar: LinearLayout
    private lateinit var pill: LinearLayout
    private lateinit var streetTitle: TextView
    private lateinit var streetCaption: TextView
    private lateinit var modeButton: FrameLayout
    private lateinit var settingsButton: FrameLayout
    private lateinit var alertBanner: LinearLayout
    private lateinit var alertText: TextView
    private lateinit var gauge: SpeedometerView
    private lateinit var driveButton: LinearLayout
    private lateinit var driveButtonIcon: ImageView
    private lateinit var driveButtonText: TextView
    private lateinit var recordWrap: LinearLayout
    private lateinit var recordButton: FrameLayout
    private lateinit var attribution: TextView
    private var settingsOverlay: View? = null
    private var searchPanel: SearchPanel? = null
    private val searchIndex by lazy { SearchIndex(this) }
    private var pinned: PlaceHit? = null
    private var placeCard: View? = null

    private val ui = Handler(Looper.getMainLooper())
    private var topInset = 0
    private var bottomInset = 0
    private var sideInset = 0
    private var lastAlertRefresh = 0L

    private val locationListener: LocationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            onNewLocation(location)
        }

        // در API 27–29 این سه متد در رابط LocationListener انتزاعی‌اند؛ اگر پیاده‌سازی نشوند
        // لامبدای Kotlin روی گوشی‌های قدیمی‌تر با AbstractMethodError کرش می‌کند.
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

        override fun onProviderEnabled(provider: String) {}

        override fun onProviderDisabled(provider: String) {}
    }

    private val roadLayerIds = arrayOf(
        "road-fill-motorway", "road-fill-trunk", "road-fill-primary", "road-fill-secondary",
        "road-fill-tertiary", "road-fill-residential", "road-fill-living",
        "road-fill-pedestrian", "road-fill-service", "road-fill-track", "road-fill-path"
    )
    private val classPriority = listOf(
        "motorway", "trunk", "primary", "secondary", "tertiary",
        "residential", "living", "pedestrian", "service", "track", "path"
    )

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // —— ثبت خطا و نمایش گزارش خطای قبلی، پیش از هر کار سنگین (کپی دارایی‌ها / MapLibre)
        CrashLogger.install(applicationContext)
        CrashLogger.consumePreviousCrash(this)?.let { report ->
            CrashLogger.showPreviousCrashDialog(this, report)
        }

        prefs = getSharedPreferences("irannav_v2", MODE_PRIVATE)
        // v3.6.0: یک بار پس از به‌روزرسانی، تم تازهٔ «روز روشن» فعال می‌شود تا ظاهر تازه دیده شود (بعد انتخاب کاربر حفظ است)
        if (!prefs.getBoolean("theme_v36_applied", false)) {
            prefs.edit().putString("theme_id", Themes.NOON_CLEAR.id).putBoolean("theme_v36_applied", true).apply()
        }
        // v3.7.0: طرح تازه («فیروزه و زر» روز؛ «شب شیشه‌ای» در تنظیمات) یک بار فعال می‌شود
        if (!prefs.getBoolean("theme_v37_applied", false)) {
            prefs.edit().putString("theme_id", Themes.FIROOZEH_ZAR.id).putBoolean("theme_v37_applied", true).apply()
        }
        theme = Themes.byId(prefs.getString("theme_id", null))
        landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        // v3: نمایش افقی (مانیتور خودرو ۱۰۲۴×۶۰۰) همیشه با حالت رانندگی سه‌بعدی شروع می‌شود؛
        // در گوشی عمودی مرور عادی دوبعدی از بالا (tilt=0) پیش‌فرض است و انتخاب کاربر حفظ می‌شود.
        // v3.6.2: گوشی عمودی همیشه با نمای عادی (بدون سرعت‌سنج) باز می‌شود؛ افقی (مانیتور خودرو) = رانندگی
        drivingMode = landscape
        assets = MapAssets(this)
        mapInfo = assets.ensureInstalled()
        ProvinceStore.init(this)
        manualStore = ManualPointStore(File(filesDir, "manual_points.json"))

        MapLibre.getInstance(applicationContext)

        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        buildUi()
        setContentView(root)
        uiAttached = true
        applyInsetsListener()
        applyThemeToUi()

        mapView.onCreate(savedInstanceState)
        mapView.getMapAsync(object : OnMapReadyCallback {
            override fun onMapReady(mapLibreMap: MapLibreMap) {
                map = mapLibreMap
                layoutWidgets()
                loadStyle()
                mapLibreMap.addOnCameraIdleListener { updateStreetAndAlerts() }
            }
        })

        if (hasLocationPermission()) startLocation() else requestPermissions(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 42
        )
    }

    override fun onStart() { super.onStart(); mapView.onStart() }
    override fun onResume() {
        super.onResume(); mapView.onResume(); if (hasLocationPermission()) startLocation()
        // v3.1: پس از نصب/حذف نقشهٔ استان در صفحهٔ مدیریت، استایل با منابع تازه بازسازی می‌شود
        if (styleLoaded && styleProvincesVersion != ProvinceStore.installedVersion) loadStyle()
    }
    override fun onPause() { super.onPause(); mapView.onPause() }
    override fun onStop() { super.onStop(); mapView.onStop() }
    override fun onDestroy() { if (isFinishing) { NavService.stop(this); NavCarry.clear() }; runCatching { searchIndex.close() }; runCatching { voice.release() }; runCatching { tts?.shutdown() }; routeExec.shutdownNow(); stopLocation(); mapView.onDestroy(); super.onDestroy() }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); mapView.onSaveInstanceState(outState) }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // v3.9.0: مسیریابی جاری با چرخش صفحه بسته نمی‌شود؛ وضعیت در حافظهٔ فرایند می‌ماند و پس از recreate ادامه می‌یابد
        if (navActive && plan != null && navDest != null) {
            NavCarry.dest = navDest; NavCarry.mode = navMode; NavCarry.plan = plan; NavCarry.tracker = tracker
        }
        recreate()
    }

    /** v3.9.0: نگه‌دارندهٔ مسیریابی بین دو نمونهٔ Activity (فقط برای recreate چرخش) */
    private object NavCarry {
        var dest: PlaceHit? = null
        var mode: TravelMode = TravelMode.CAR
        var plan: NavEngine.Plan? = null
        var tracker: RouteTracker? = null
        fun clear() { dest = null; plan = null; tracker = null }
    }

    /** v3.9.0: ادامهٔ مسیریابی پس از چرخش، بدون اعلام صوتی دوباره و بدون مسیریابی از نو */
    private fun resumeCarriedNavigation() {
        val d = NavCarry.dest ?: return
        val p = NavCarry.plan ?: run { NavCarry.clear(); return }
        navDest = d; navMode = NavCarry.mode
        plan = p; plans = listOf(p)
        tracker = NavCarry.tracker ?: RouteTracker(p.route.points, p.steps, destLat = d.lat, destLon = d.lon)
        NavCarry.clear()
        navActive = true
        followSuspended = false
        ensureTts()
        topBar.visibility = View.GONE
        if (!drivingMode) toggleDriving()
        showNavBanner()
        showRouteCard(p, null)
        updateGaugeVisibility()
        pushRoute()
        NavService.start(this, "به: " + d.title)
        lastLocation?.let { onNavLocation(it) }
        followUser()
    }

    private fun hasLocationPermission(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 42 && hasLocationPermission()) startLocation()
    }

    // ---------------------------------------------------------------- MapLibre style

    private fun buildStyleJson(): String {
        val info = mapInfo ?: assets.ensureInstalled()
        return StyleBuilder.build(
            theme = theme,
            mbtilesUrl = info.mbtilesUrl,
            glyphsUrl = assets.glyphsUrl,
            spriteUrl = assets.spriteUrl,
            bounds = info.bounds,
            centerLon = info.centerLon,
            centerLat = info.centerLat,
            extraSources = ProvinceStore.installed().values.map {
                StyleBuilder.ExtraSource(it.id, "mbtiles://" + ProvinceStore.fileFor(it.id, it.fileName).absolutePath,
                    doubleArrayOf(it.minLon, it.minLat, it.maxLon, it.maxLat), it.minzoom, it.maxzoom)
            }.also { styleProvincesVersion = ProvinceStore.installedVersion }
        )
    }

    private fun loadStyle() {
        val m = map ?: return
        styleLoaded = false
        m.setStyle(Style.Builder().fromJson(buildStyleJson())) { loaded ->
            style = loaded
            styleLoaded = true
            pushManualPoints()
            pushUserLocation()
            pushPin()
            pushRoute()
            positionInitialCamera()
            updateStreetAndAlerts()
            if (NavCarry.dest != null) resumeCarriedNavigation()
        }
    }

    private fun positionInitialCamera() {
        val m = map ?: return
        val info = mapInfo ?: return
        val target = lastLocation?.let { LatLng(it.latitude, it.longitude) } ?: LatLng(info.centerLat, info.centerLon)
        val pos = if (drivingMode) {
            CameraPosition.Builder().target(target).zoom(16.2).tilt(52.0).bearing(headingDeg).build()
        } else {
            CameraPosition.Builder().target(target).zoom(14.2).tilt(0.0).bearing(0.0).build()
        }
        m.moveCamera(CameraUpdateFactory.newCameraPosition(pos))
    }

    private fun pushUserLocation() {
        if (!styleLoaded) return
        val loc = lastLocation
        val features = JSONArray()
        if (loc != null) {
            val f = JSONObject()
            f.put("type", "Feature")
            f.put("geometry", JSONObject()
                .put("type", "Point")
                .put("coordinates", JSONArray().put(loc.longitude).put(loc.latitude)))
            f.put("properties", JSONObject().put("accuracy", if (loc.hasAccuracy()) loc.accuracy.toDouble() else 15.0))
            features.put(f)
        }
        val fc = JSONObject().put("type", "FeatureCollection").put("features", features)
        style?.getSourceAs<GeoJsonSource>("user")?.setGeoJson(fc.toString())
    }

    private fun pushManualPoints() {
        if (!styleLoaded) return
        val features = JSONArray()
        for (p in manualStore.all()) {
            val f = JSONObject()
            f.put("type", "Feature")
            f.put("geometry", JSONObject()
                .put("type", "Point")
                .put("coordinates", JSONArray().put(p.lon).put(p.lat)))
            val props = JSONObject()
            props.put("id", p.id)
            props.put("kind", if (p.kind == MANUAL_KIND_CAMERA) "camera" else "hazard")
            f.put("properties", props)
            features.put(f)
        }
        val fc = JSONObject().put("type", "FeatureCollection").put("features", features)
        style?.getSourceAs<GeoJsonSource>("manual")?.setGeoJson(fc.toString())
    }

    // ---------------------------------------------------------------- location

    private fun startLocation() {
        if (locationListening) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        locationListening = true
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, Looper.getMainLooper())
        } catch (_: Throwable) {
        }
        try {
            lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2500L, 0f, locationListener, Looper.getMainLooper())
        } catch (_: Throwable) {
        }
        try {
            for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
                val l = lm.getLastKnownLocation(p)
                if (l != null && (lastLocation == null || l.time > lastLocation!!.time)) onNewLocation(l)
            }
        } catch (_: Throwable) {
        }
    }

    private fun stopLocation() {
        if (!locationListening) return
        locationListening = false
        try {
            (getSystemService(Context.LOCATION_SERVICE) as? LocationManager)?.removeUpdates(locationListener)
        } catch (_: Throwable) {
        }
    }

    private fun onNewLocation(loc: Location) {
        val prev = lastLocation
        var rawSpeed = 0.0
        if (loc.hasSpeed()) {
            rawSpeed = loc.speed * 3.6
        } else if (prev != null) {
            val dt = (loc.time - prev.time) / 1000.0
            if (dt > 0.2) rawSpeed = Geo.distanceMeters(prev.latitude, prev.longitude, loc.latitude, loc.longitude) / dt * 3.6
        }
        val smoothed = smoother.onSample(rawSpeed, SystemClock.elapsedRealtime())
        speedKmh = smoothed
        if (loc.hasBearing() && rawSpeed > 3.0) {
            headingDeg = loc.bearing.toDouble()
        } else if (prev != null) {
            val d = Geo.distanceMeters(prev.latitude, prev.longitude, loc.latitude, loc.longitude)
            // v3.5: در توقف/سرعت کم جهت با نویز GPS نچرخد
            if (d > 4.0 && rawSpeed > 8.0) headingDeg = Geo.bearingDegrees(prev.latitude, prev.longitude, loc.latitude, loc.longitude)
        }
        lastLocation = loc
        hasFix = true
        runOnUiThread {
            gauge.speedKmh = speedKmh.roundToInt()
            gauge.hasFix = true
            pushUserLocation()
            if (navActive) { onNavLocation(loc); overspeedCheck() }
            autoDrivingCheck()
            if (drivingMode) followUser()
            updateStreetAndAlerts()
        }
    }

    private fun followUser() {
        val m = map ?: return
        val loc = lastLocation ?: return
        if (!styleLoaded) return
        // v3.3: پس از انتخاب نتیجهٔ جستجو یا پیش‌نمایش مسیر، دوربین دنبال کاربر برنمی‌گردد تا «موقعیت من» زده شود
        val now = SystemClock.elapsedRealtime()
        // v3.4.2: حین راهنمایی، توقف دنبال‌کردن (جستجو/نمایش کل مسیر) فقط ۱۲ ثانیه است و دوربین خودش برمی‌گردد
        if (followSuspended) {
            if (navActive && now - followSuspendedAt > 12_000) followSuspended = false else return
        }
        if (now - lastFollowMs < 500) return
        lastFollowMs = now
        val zoom = m.cameraPosition.zoom.coerceIn(15.4, 18.5)
        val pos = CameraPosition.Builder()
            .target(LatLng(loc.latitude, loc.longitude))
            .zoom(zoom)
            .tilt(52.0)
            .bearing(headingDeg)
            .build()
        m.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 900)
    }

    // ---------------------------------------------------------------- driving mode

    private fun toggleDriving() {
        drivingMode = !drivingMode
        if (!drivingMode) manual2dAt = SystemClock.elapsedRealtime()
        if (!landscape) prefs.edit().putBoolean("driving_mode_port", drivingMode).apply()
        applyDrivingUi()
        val m = map ?: return
        val loc = lastLocation
        val target = loc?.let { LatLng(it.latitude, it.longitude) } ?: m.cameraPosition.target ?: return
        val pos = if (drivingMode) {
            CameraPosition.Builder().target(target).zoom(16.3).tilt(52.0).bearing(headingDeg).build()
        } else {
            CameraPosition.Builder().target(target).zoom(15.2).tilt(0.0).bearing(0.0).build()
        }
        m.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 1200)
    }

    private fun applyDrivingUi() {
        driveButtonText.text = if (drivingMode) "نمای دوبعدی" else "حالت رانندگی"
        driveButtonIcon.setImageResource(if (drivingMode) R.drawable.ic_nav else R.drawable.ic_layers)
        driveButtonIcon.setColorFilter(Color.parseColor(theme.accent))
        driveButton.background = roundedBg(
            if (drivingMode) blend(Color.parseColor(theme.uiSurface), Color.parseColor(theme.accent), 0.22f) else Color.parseColor(theme.glass),
            28f, Color.parseColor(theme.divider), 1f
        )
        driveButtonText.setTextColor(Color.parseColor(if (drivingMode) theme.accent else theme.uiText))
        driveButton.contentDescription = if (drivingMode) "بازگشت به نمای دوبعدی" else "رفتن به حالت رانندگی"
        gauge.limitKmh = currentLimit
        updateGaugeVisibility()
    }

    /** v3.6.0: سرعت‌سنج فقط حین راهنمایی یا حالت رانندگی (دستی یا سه‌بعدی خودکار v3.4.2) دیده می‌شود. */
    private fun updateGaugeVisibility() {
        if (!::gauge.isInitialized) return
        val show = navActive || drivingMode
        if (show == (gauge.visibility == View.VISIBLE && gauge.tag != "hiding")) return
        gauge.animate().cancel()
        if (show) {
            gauge.tag = null
            if (gauge.visibility != View.VISIBLE) { gauge.alpha = 0f; gauge.scaleX = 0.85f; gauge.scaleY = 0.85f }
            gauge.visibility = View.VISIBLE
            gauge.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()
        } else {
            gauge.tag = "hiding"
            gauge.animate().alpha(0f).scaleX(0.85f).scaleY(0.85f).setDuration(200)
                .withEndAction { if (gauge.tag == "hiding") { gauge.visibility = View.GONE; gauge.tag = null } }.start()
        }
    }

    // ---------------------------------------------------------------- street & alerts

    private fun updateStreetAndAlerts() {
        if (!styleLoaded) return
        val mv = mapView
        val m = map ?: return
        val w = mv.width
        val h = mv.height
        if (w <= 0 || h <= 0) return

        var userPx: PointF? = null
        val loc = lastLocation
        if (loc != null) {
            val p = m.projection.toScreenLocation(LatLng(loc.latitude, loc.longitude))
            if (p.x in -40f..(w + 40f) && p.y in -40f..(h + 40f)) userPx = p
        }
        val queryPoint = userPx ?: PointF(w / 2f, h / 2f)

        // نام خیابان زیر نشانگر
        var bestName: String? = null
        var bestRank = 99
        var limit = 0
        try {
            val feats = m.queryRenderedFeatures(queryPoint, *roadLayerIds)
            for (f in feats) {
                val name = f.getStringProperty("name") ?: continue
                val cls = f.getStringProperty("class") ?: ""
                val rank = classPriority.indexOf(cls).let { if (it < 0) 50 else it }
                if (rank < bestRank) {
                    bestRank = rank
                    bestName = name
                    val ms: Number? = f.getNumberProperty("maxspeed")
                    if (ms != null) limit = ms.toInt()
                }
            }
        } catch (_: Throwable) {
        }
        currentLimit = limit
        gauge.limitKmh = limit
        if (!bestName.isNullOrBlank()) {
            currentStreet = bestName!!
            streetTitle.text = currentStreet
            streetCaption.text = "خیابان فعلی"
        } else if (!currentStreet.isNotEmpty()) {
            streetTitle.text = if (hasFix) "نام خیابان پیدا نشد" else "در حال یافتن موقعیت…"
            streetCaption.text = "کجا می‌روید؟ · مسیریاب آفلاین"
        }

        // هشدار دست‌انداز / دوربین نزدیک
        if (loc == null) {
            alertBanner.visibility = View.GONE
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastAlertRefresh < 450) return
        lastAlertRefresh = now
        updateAlert(loc, userPx, queryPoint)
    }

    private fun updateAlert(loc: Location, userPx: PointF?, queryPoint: PointF?) {
        var bestText: String? = null
        var bestDist = Double.MAX_VALUE
        var bestCam: String? = null
        var bestCamLimit = 0

        // نقاط ثبت دستی (همیشه و بدون نیاز به رندر)
        for (p in manualStore.all()) {
            val d = Geo.distanceMeters(loc.latitude, loc.longitude, p.lat, p.lon)
            val limitM = if (p.kind == MANUAL_KIND_CAMERA) 550.0 else 220.0
            if (d > limitM) continue
            if (speedKmh >= 5.0) {
                val brg = Geo.bearingDegrees(loc.latitude, loc.longitude, p.lat, p.lon)
                if (Geo.angleDifference(brg, headingDeg) > 80.0) continue
            }
            if (d < bestDist) {
                bestDist = d
                val distTxt = PersianFormat.digits(Math.max(1, Math.round(d).toInt())) + " متری"
                bestText = if (p.kind == MANUAL_KIND_CAMERA) "دوربین سرعت (ثبت شما) در $distTxt"
                else "دست‌انداز (ثبت شما) در $distTxt"
                bestCam = if (p.kind == MANUAL_KIND_CAMERA) "%.4f,%.4f".format(java.util.Locale.US, p.lat, p.lon) else null
                bestCamLimit = 0
            }
        }

        // دوربین و دست‌انداز از کاشی‌های برداری از طریق query
        if (userPx != null) {
            try {
                val rect = RectF(userPx.x - 280f, userPx.y - 280f, userPx.x + 280f, userPx.y + 280f)
                val mp = map ?: return
                val feats = mp.queryRenderedFeatures(rect, "camera-icon", "hazard-icon")
                for (f in feats) {
                    val g = f.geometry()
                    if (g !is org.maplibre.geojson.Point) continue
                    val lat = g.latitude()
                    val lon = g.longitude()
                    val camera = f.getStringProperty("kind") == "camera" || f.getNumberProperty("maxspeed") != null
                    val limitM = if (camera) 550.0 else 220.0
                    val d = Geo.distanceMeters(loc.latitude, loc.longitude, lat, lon)
                    if (d > limitM) continue
                    if (speedKmh >= 5.0) {
                        val brg = Geo.bearingDegrees(loc.latitude, loc.longitude, lat, lon)
                        if (Geo.angleDifference(brg, headingDeg) > 80.0) continue
                    }
                    if (d < bestDist) {
                        bestDist = d
                        val distTxt = PersianFormat.digits(Math.max(1, Math.round(d).toInt())) + " متری"
                        val ms: Number? = f.getNumberProperty("maxspeed")
                        bestCam = if (camera) "%.4f,%.4f".format(java.util.Locale.US, lat, lon) else null
                        bestCamLimit = ms?.toInt() ?: 0
                        bestText = when {
                            camera && ms != null -> "دوربین سرعت در $distTxt · محدودیت ${PersianFormat.digits(ms.toInt())}"
                            camera -> "دوربین سرعت در $distTxt"
                            else -> "دست‌انداز در $distTxt"
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }

        // v3.5.0: هر دوربین یک بار در هر مسیریابی گفته می‌شود
        val cam = bestCam
        if (navActive && cam != null && spokenCameras.add(cam)) speak(SpeechCue.camera(bestCamLimit))
        val txt = bestText
        if (txt == null) {
            alertBanner.visibility = View.GONE
        } else {
            alertText.text = txt
            alertBanner.visibility = View.VISIBLE
        }
    }

    // ---------------------------------------------------------------- quick record

    private fun askQuickRecord() {
        val items = arrayOf("دوربین سرعت", "دست‌انداز (سرعت‌گیر)")
        AlertDialog.Builder(this, R.style.IranNavDialog)
            .setTitle("ثبت سریع در همین نقطه")
            .setItems(items) { _, which ->
                val lat: Double
                val lon: Double
                val loc = lastLocation
                if (loc != null) {
                    lat = loc.latitude; lon = loc.longitude
                } else {
                    val t = map?.cameraPosition?.target
                    if (t == null) {
                        toast("موقعیت مکانی هنوز مشخص نیست")
                        return@setItems
                    }
                    lat = t.latitude; lon = t.longitude
                }
                val kind = if (which == 0) MANUAL_KIND_CAMERA else MANUAL_KIND_HAZARD
                manualStore.add(kind, lat, lon)
                pushManualPoints()
                toast("ثبت شد — آفلاین روی نقشه و هشدارها")
                updateStreetAndAlerts()
            }
            .setNegativeButton("انصراف", null)
            .show()
    }

    // ---------------------------------------------------------------- offline search (v3.2)

    private fun openSearch(forOrigin: Boolean = false) {
        if (searchPanel != null) return
        val p = SearchPanel(
            this, theme, searchIndex,
            runCatching { resources.getFont(R.font.vazirmatn_regular) }.getOrNull(),
            runCatching { resources.getFont(R.font.vazirmatn_bold) }.getOrNull(),
            here = { lastLocation?.let { it.latitude to it.longitude } },
            onPick = { hit ->
                saveHistory(SearchHistory.add(loadHistory(), hit))
                closeSearch()
                if (forOrigin && navDest != null) { navOrigin = hit; computeRoute(fitCamera = true) } else showPlace(hit)
            },
            onClose = { closeSearch() },
            history = loadHistory(),
            onClearHistory = { saveHistory(emptyList()) },
            hint = if (forOrigin) "مبدأ: جستجوی مکان…" else "جستجوی مکان، خیابان، محله…"
        )
        searchPanel = p
        overlay.addView(p, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        p.focus()
    }

    private fun loadHistory() = SearchHistory.decode(prefs.getString("search_history", null))
    private fun saveHistory(l: List<PlaceHit>) = prefs.edit().putString("search_history", SearchHistory.encode(l)).apply()

    private fun closeSearch() {
        searchPanel?.let { overlay.removeView(it) }
        searchPanel = null
    }

    @Deprecated("Activity.onBackPressed")
    override fun onBackPressed() {
        when {
            searchPanel != null -> searchPanel?.dismiss()
            settingsOverlay != null -> closeSettings()
            routeCard != null || navActive -> endNavigation()
            placeCard != null -> clearPlace()
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    private fun pushPin() {
        if (!styleLoaded) return
        val features = JSONArray()
        pinned?.let { h ->
            features.put(JSONObject().put("type", "Feature")
                .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray().put(h.lon).put(h.lat)))
                .put("properties", JSONObject().put("name", h.title)))
        }
        style?.getSourceAs<GeoJsonSource>("pin")?.setGeoJson(JSONObject().put("type", "FeatureCollection").put("features", features).toString())
    }

    private fun showPlace(h: PlaceHit) {
        pinned = h
        followSuspended = true; followSuspendedAt = SystemClock.elapsedRealtime()
        pushPin()
        if (drivingMode && !landscapeNow()) toggleDriving()
        map?.animateCamera(CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder().target(LatLng(h.lat, h.lon)).zoom(16.0).tilt(0.0).bearing(0.0).build()), 1200)
        placeCard?.let { overlay.removeView(it) }
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.setPadding(dp(16), dp(12), dp(16), dp(12))
        card.isClickable = true
        val t = TextView(this)
        t.text = h.title
        t.textSize = 19f
        t.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        t.setTextColor(Color.parseColor(theme.uiText))
        card.addView(t)
        val sub = TextView(this)
        val loc = lastLocation
        sub.text = SearchRank.typeFa(h.type) + (if (loc != null) " · " + PersianFormat.distance(
            Geo.distanceMeters(loc.latitude, loc.longitude, h.lat, h.lon)) else "")
        sub.textSize = 13f
        sub.setTextColor(Color.parseColor(theme.uiTextDim))
        card.addView(sub)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, dp(10), 0, 0)
        val go = TextView(this)
        go.text = "مسیریابی به اینجا"
        go.textSize = 15f
        go.gravity = Gravity.CENTER
        go.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        go.setTextColor(Color.parseColor(theme.onAccent))
        go.background = roundedBg(Color.parseColor(theme.accent), 24f, Color.parseColor("#22FFFFFF"), 1f)
        go.elevation = dp(2).toFloat()
        go.setOnClickListener { routeTo(h) }
        row.addView(go, LinearLayout.LayoutParams(0, dp(52), 1f))
        row.addView(closeButton { clearPlace() }, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(8) })
        card.addView(row)
        placeCard = card
        attachSheet(card, 380)
    }

    /** v3.6.0: دکمهٔ بستن ✕ با هدف لمسی ۵۲dp و توضیح فارسی */
    private fun closeButton(onClick: () -> Unit): TextView {
        val x = TextView(this)
        x.text = "✕"
        x.textSize = 18f
        x.gravity = Gravity.CENTER
        x.setTextColor(Color.parseColor(theme.uiText))
        x.background = roundedBg(Color.parseColor(theme.glass), 26f, Color.parseColor(theme.divider), 1f)
        x.contentDescription = "بستن"
        x.setOnClickListener { onClick() }
        return x
    }

    private fun clearPlace() {
        placeCard?.let { overlay.removeView(it) }
        placeCard = null
        liftBottomWidgets()
        pinned = null
        pushPin()
        if (!navActive && routeCard == null) followSuspended = false
    }

    private fun landscapeNow() = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    // ---------------------------------------------------------------- offline routing (v3.3, فاز D)

    private val navEngine by lazy { NavEngine(this) }
    private val routeExec = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var plan: NavEngine.Plan? = null
    private var plans: List<NavEngine.Plan> = emptyList()   // v3.3: مسیر اصلی + جایگزین‌ها
    private var tracker: RouteTracker? = null
    private var navDest: PlaceHit? = null
    private var navOrigin: PlaceHit? = null          // null = موقعیت فعلی
    private var navMode = TravelMode.CAR
    private var navActive = false
    private var routeCard: LinearLayout? = null
    private var navBanner: LinearLayout? = null
    private var navBannerMain: TextView? = null
    private var navBannerSub: TextView? = null
    private var navBannerIcon: ManeuverIconView? = null
    private var navInfo: TextView? = null
    // v3.7.0: زمان درشت رنگی و «مسافت · رسیدن» در کارت پایین؛ چیپ «سپس …» زیر بنر
    private var navTime: TextView? = null
    private var navMeta: TextView? = null
    private var navThen: TextView? = null
    /** v3.8.0: انتخاب «مسیرهای دیگر» حین مسیریابی باز است (جایگزین‌ها روی نقشه دیده می‌شوند) */
    private var navAlts = false
    private var lastRerouteMs = 0L
    private var routing = false
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsWarned = false
    private var graphFetchTried = false
    // v3.5.0: سخنگوی فارسی آفلاین (کلیپ‌های Opus) با بازگشت به TTS گوشی
    private val voice by lazy { VoicePrompter(applicationContext, { voiceMode() }, { tts }, { ttsReady }) }
    private var navMuteButton: TextView? = null
    private val spokenCameras = HashSet<String>()
    private var lastOverspeedMs = 0L
    private var overspeedFixes = 0

    private fun voiceMode(): String {
        val m = prefs.getString("voice_mode", VoicePrompter.MODE_CLIPS) ?: VoicePrompter.MODE_CLIPS
        // v3.6.0: «مصنوعی» (Piper) از تنظیمات حذف شد؛ انتخاب قدیمی به سخنگوی مرد می‌رود (Piper جایگزین می‌ماند)
        return if (m == VoicePrompter.MODE_PIPER) VoicePrompter.MODE_MALE else m
    }

    /** v3.3: «مسیریابی به اینجا» با مسیریاب داخلی آفلاین (به‌جای geo:) */
    private fun routeTo(h: PlaceHit) {
        navDest = h
        navOrigin = null
        placeCard?.let { overlay.removeView(it) }
        placeCard = null
        computeRoute(fitCamera = true)
    }

    private fun originLatLon(): Pair<Double, Double>? =
        navOrigin?.let { it.lat to it.lon } ?: lastLocation?.let { it.latitude to it.longitude }

    private fun computeRoute(fitCamera: Boolean, reroute: Boolean = false) {
        val dest = navDest ?: return
        val from = originLatLon()
        if (from == null) {
            toast("موقعیت فعلی هنوز پیدا نشده؛ مبدأ را از جستجو انتخاب کنید")
            showRouteCard(null, "موقعیت فعلی در دسترس نیست")
            return
        }
        if (routing) return
        routing = true
        if (!reroute) showRouteCard(null, "در حال مسیریابی…")
        val mode = navMode
        routeExec.execute {
            val res = runCatching { navEngine.plan(from.first, from.second, dest.lat, dest.lon, mode, alternatives = !reroute) }
                .getOrElse { Result.failure(it) }
            runOnUiThread {
                routing = false
                if (navDest !== dest) return@runOnUiThread
                res.onSuccess { list ->
                    val p = list.first()
                    plans = list
                    plan = p
                    tracker = RouteTracker(p.route.points, p.steps, destLat = dest.lat, destLon = dest.lon)
                    pushRoute()
                    if (reroute) {
                        if (navAlts) { navAlts = false; showRouteCard(p, null) }
                        speak(SpeechCue.rerouted())
                        updateNavBanner(null)
                    } else {
                        showRouteCard(p, null)
                        if (fitCamera) fitRoute(p)
                    }
                }.onFailure { e ->
                    if (reroute) return@onFailure
                    plan = null; tracker = null; plans = emptyList()
                    pushRoute()
                    showRouteCard(null, e.message ?: "مسیریابی ناموفق بود")
                    // استان‌هایی که پیش از v3.3 نصب شده‌اند گراف ندارند: یک بار دریافت و دوباره تلاش
                    if (e is NavEngine.Failure && !graphFetchTried) { graphFetchTried = true; ProvinceStore.fetchMissingGraphs {
                        if (navDest === dest && plan == null && navEngine.graphFiles().size > 1) computeRoute(fitCamera)
                    } }
                }
            }
        }
    }

    private fun pushRoute() {
        if (!styleLoaded) return
        val features = JSONArray()
        plan?.let { p ->
            val coords = JSONArray()
            val pts = p.route.points
            var k = 0
            while (k < pts.size) { coords.put(JSONArray().put(pts[k + 1]).put(pts[k])); k += 2 }
            if (coords.length() >= 2) features.put(JSONObject().put("type", "Feature")
                .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords))
                .put("properties", JSONObject()))
        }
        style?.getSourceAs<GeoJsonSource>("route")?.setGeoJson(JSONObject().put("type", "FeatureCollection").put("features", features).toString())
        // جایگزین‌ها فقط در پیش‌نمایش
        val alts = JSONArray()
        if (!navActive || navAlts) for (q in plans) {
            if (q === plan) continue
            val coords = JSONArray()
            val pts = q.route.points
            var k = 0
            while (k < pts.size) { coords.put(JSONArray().put(pts[k + 1]).put(pts[k])); k += 2 }
            if (coords.length() >= 2) alts.put(JSONObject().put("type", "Feature")
                .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords)).put("properties", JSONObject()))
        }
        style?.getSourceAs<GeoJsonSource>("route-alt")?.setGeoJson(JSONObject().put("type", "FeatureCollection").put("features", alts).toString())
    }

    /** v3.8.0: «مسیرهای دیگر» حین مسیریابی — از موقعیت فعلی تا مقصد با جایگزین‌ها (همان NavEngine.plan) */
    private fun showNavAlternatives() {
        val dest = navDest ?: return
        val here = lastLocation
        if (here == null) { toast("موقعیت فعلی هنوز پیدا نشده"); return }
        if (routing) return
        routing = true
        toast("در حال یافتن مسیرهای دیگر…")
        val mode = navMode
        routeExec.execute {
            val res = runCatching { navEngine.plan(here.latitude, here.longitude, dest.lat, dest.lon, mode, alternatives = true) }
                .getOrElse { Result.failure(it) }
            runOnUiThread {
                routing = false
                if (!navActive || navDest !== dest) return@runOnUiThread
                val list = res.getOrNull()
                if (list == null || list.size < 2) { toast("مسیر دیگری پیدا نشد"); return@runOnUiThread }
                plans = list
                navAlts = true
                pushRoute()
                fitRoute(list.first())
                showRouteCard(plan, null)
            }
        }
    }

    /** v3.8.0: یکی از مسیرهای دیگر انتخاب شد: راهنمایی روی آن ادامه می‌یابد */
    private fun chooseNavAlternative(q: NavEngine.Plan?) {
        navAlts = false
        if (q != null) {
            plan = q
            tracker = RouteTracker(q.route.points, q.steps, destLat = navDest?.lat ?: Double.NaN, destLon = navDest?.lon ?: Double.NaN)
        }
        pushRoute()
        updateNavBanner(null)
        showRouteCard(plan, null)
        followSuspended = false
        followUser()
    }

    private fun selectPlan(i: Int) {
        val p = plans.getOrNull(i) ?: return
        plan = p
        tracker = RouteTracker(p.route.points, p.steps, destLat = navDest?.lat ?: Double.NaN, destLon = navDest?.lon ?: Double.NaN)
        pushRoute()
        showRouteCard(p, null)
    }

    private fun fitRoute(p: NavEngine.Plan) {
        val m = map ?: return
        val pts = p.route.points
        if (pts.size < 4) return
        val b = LatLngBounds.Builder()
        var k = 0
        while (k < pts.size) { b.include(LatLng(pts[k], pts[k + 1])); k += 2 }
        val bounds = runCatching { b.build() }.getOrNull() ?: return
        followSuspended = true; followSuspendedAt = SystemClock.elapsedRealtime()
        val pad = dp(if (landscapeNow()) 60 else 70)
        runCatching {
            m.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, pad, topInset + dp(90), pad,
                bottomInset + dp(if (landscapeNow()) 150 else 260)), 1000)
        }
    }

    private fun summary(p: NavEngine.Plan, remainingM: Double? = null): String {
        val dist = remainingM ?: p.route.distanceM
        val secs = if (remainingM == null) p.route.durationS else p.route.durationS * (remainingM / p.route.distanceM.coerceAtLeast(1.0))
        val mins = Math.max(1, Math.round(secs / 60.0).toInt())
        val eta = java.util.Calendar.getInstance().apply { add(java.util.Calendar.SECOND, secs.toInt()) }
        // v3.3: «·» در فونت فارسی شبیه «۰» دیده می‌شد
        return PersianFormat.duration(mins) + "  —  " + PersianFormat.distance(dist) + "  —  رسیدن " +
            PersianFormat.clock(eta.get(java.util.Calendar.HOUR_OF_DAY), eta.get(java.util.Calendar.MINUTE))
    }

    /** v3.7.0: زمان، مسافت و ساعت رسیدن جدا (همان محاسبهٔ summary) */
    private fun summaryParts(p: NavEngine.Plan, remainingM: Double? = null): Triple<String, String, String> {
        val dist = remainingM ?: p.route.distanceM
        val secs = if (remainingM == null) p.route.durationS else p.route.durationS * (remainingM / p.route.distanceM.coerceAtLeast(1.0))
        val mins = Math.max(1, Math.round(secs / 60.0).toInt())
        val eta = java.util.Calendar.getInstance().apply { add(java.util.Calendar.SECOND, secs.toInt()) }
        return Triple(PersianFormat.duration(mins), PersianFormat.distance(dist),
            "رسیدن " + PersianFormat.clock(eta.get(java.util.Calendar.HOUR_OF_DAY), eta.get(java.util.Calendar.MINUTE)))
    }

    private fun setEta(p: NavEngine.Plan, remainingM: Double?) {
        val (t, d, e) = summaryParts(p, remainingM)
        navTime?.text = t
        navMeta?.text = "$d  —  $e"
    }

    /** v3.7.0: دکمهٔ قرمز پرشده (پایان) */
    private fun dangerButton(text: String, onClick: () -> Unit): TextView {
        val b = navButton(text, false, onClick)
        b.setTextColor(Color.WHITE)
        b.background = roundedBg(Color.parseColor(theme.danger), 24f, Color.parseColor("#22FFFFFF"), 1f)
        return b
    }

    private fun navButton(text: String, primary: Boolean, onClick: () -> Unit): TextView {
        val b = TextView(this)
        b.text = text
        b.textSize = if (landscapeNow()) 15f else 14f
        b.gravity = Gravity.CENTER
        b.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        b.setTextColor(if (primary) Color.parseColor(theme.onAccent) else Color.parseColor(theme.uiText))
        b.background = if (primary) roundedBg(Color.parseColor(theme.accent), 24f, Color.parseColor("#22FFFFFF"), 1f)
        else roundedBg(Color.parseColor(theme.glass), 24f, Color.parseColor(theme.divider), 1f)
        b.minHeight = dp(48)
        b.contentDescription = text.replace("\n", " ")
        b.setPadding(dp(12), 0, dp(12), 0)
        b.setOnClickListener { onClick() }
        return b
    }

    /** کارت پایین: پیش‌نمایش مسیر (مبدأ، مقصد، مسافت/زمان، خودرو/پیاده، شروع) یا نوار حین مسیریابی. */
    private fun showRouteCard(p: NavEngine.Plan?, message: String?) {
        routeCard?.let { overlay.removeView(it) }
        val dest = navDest ?: return
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.setPadding(dp(16), dp(12), dp(16), dp(12))
        card.isClickable = true
        fun line(text: String, size: Float, bold: Boolean, color: String): TextView {
            val t = TextView(this)
            t.text = text; t.textSize = size; t.maxLines = 2
            if (bold) t.setTypeface(resources.getFont(R.font.vazirmatn_bold))
            t.setTextColor(Color.parseColor(color))
            card.addView(t)
            return t
        }
        // v3.7.0: زمان درشت به رنگ تأکید + «مسافت — رسیدن» کنار آن
        fun etaRow(pp: NavEngine.Plan, remaining: Double?) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.layoutDirection = View.LAYOUT_DIRECTION_RTL
            val t = TextView(this)
            t.textSize = if (landscapeNow()) 30f else 28f
            t.setTypeface(resources.getFont(R.font.vazirmatn_bold))
            t.setTextColor(Color.parseColor(theme.accent))
            t.includeFontPadding = false
            t.maxLines = 1
            val m = TextView(this)
            m.textSize = 14f
            m.setTextColor(Color.parseColor(theme.uiTextDim))
            m.maxLines = 1
            r.addView(t)
            r.addView(m, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) })
            card.addView(r)
            navTime = t; navMeta = m
            setEta(pp, remaining)
        }
        if (navActive && p != null) {
            etaRow(p, tracker?.let { (it.totalM - it.alongM).coerceAtLeast(0.0) })
            line("به: " + dest.title, 15f, true, theme.uiText)
            navInfo = null
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.setPadding(0, dp(10), 0, 0)
            if (navAlts && plans.size > 1) {
                // v3.8.0: چیپ‌های مسیرهای دیگر از موقعیت فعلی؛ «ادامهٔ همین مسیر» انتخاب را می‌بندد
                val chips = LinearLayout(this)
                chips.orientation = LinearLayout.HORIZONTAL
                chips.setPadding(0, dp(8), 0, 0)
                plans.forEachIndexed { i, q ->
                    val mins = Math.max(1, Math.round(q.route.durationS / 60.0).toInt())
                    val label = PersianFormat.duration(mins) + (if (q.via.isNotEmpty()) "\nاز " + q.via else "")
                    val chip = navButton(label, false) { chooseNavAlternative(q) }
                    chip.textSize = 12.5f; chip.maxLines = 2
                    chip.setPadding(dp(6), dp(4), dp(6), dp(4))
                    chips.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (i > 0) marginStart = dp(6) })
                }
                card.addView(chips)
                row.addView(navButton("ادامهٔ همین مسیر", true) { chooseNavAlternative(null) }, LinearLayout.LayoutParams(0, dp(52), 1.3f))
            } else {
                row.addView(navButton("مسیرهای دیگر", true) { showNavAlternatives() }, LinearLayout.LayoutParams(0, dp(52), 1.3f))
            }
            row.addView(dangerButton("پایان") { endNavigation() }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginStart = dp(8) })
            card.addView(row)
        } else {
            navTime = null; navMeta = null
            if (p != null) etaRow(p, null)
            line("به: " + dest.title, 16f, true, theme.uiText)
            val from = line("از: " + (navOrigin?.title ?: "موقعیت فعلی") + "  (تغییر)", 13f, false, theme.accent)
            from.setOnClickListener { openSearch(forOrigin = true) }
            if (p == null) line(message ?: "", 14f, false, theme.uiTextDim)
            if (p != null && plans.size > 1) {
                // v3.3: انتخاب بین مسیرهای پیشنهادی
                val chips = LinearLayout(this)
                chips.orientation = LinearLayout.HORIZONTAL
                chips.setPadding(0, dp(8), 0, 0)
                plans.forEachIndexed { i, q ->
                    val mins = Math.max(1, Math.round(q.route.durationS / 60.0).toInt())
                    val label = PersianFormat.duration(mins) + (if (q.via.isNotEmpty()) "\nاز " + q.via else "")
                    val chip = navButton(label, q === p) { selectPlan(i) }
                    chip.textSize = 12.5f; chip.maxLines = 2
                    chip.setPadding(dp(6), dp(4), dp(6), dp(4))
                    chips.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (i > 0) marginStart = dp(6) })
                }
                card.addView(chips)
            }
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.setPadding(0, dp(10), 0, 0)
            if (p != null) row.addView(navButton("شروع", true) { startNavigation() }, LinearLayout.LayoutParams(0, dp(52), 1.3f))
            val modeLp = LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginStart = dp(8) }
            row.addView(navButton(if (navMode == TravelMode.CAR) "خودرو ⇄ پیاده" else "پیاده ⇄ خودرو", false) {
                navMode = if (navMode == TravelMode.CAR) TravelMode.FOOT else TravelMode.CAR
                computeRoute(fitCamera = true)
            }, modeLp)
            row.addView(closeButton { endNavigation() }, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(8) })
            card.addView(row)
        }
        // v3.6.0: bottom sheet در حالت عمودی؛ دکمه‌های پایین بالای آن می‌روند (liftBottomWidgets)
        routeCard = card
        attachSheet(card, 420)
    }

    private fun startNavigation() {
        val p = plan ?: return
        val here = lastLocation
        if (here == null) { toast("برای راهنمایی، موقعیت فعلی لازم است"); return }
        // مبدأ انتخابی یا دور از ابتدای مسیر: راهنمایی از موقعیت واقعی (مسیر از همین‌جا دوباره حساب می‌شود)
        val start = p.route.start
        val needReroute = navOrigin != null || Geo.distanceMeters(here.latitude, here.longitude, start.lat, start.lon) > 60
        navOrigin = null
        navActive = true
        followSuspended = false
        ensureTts()
        spokenCameras.clear()
        speak(SpeechCue.navStarted())
        topBar.visibility = View.GONE
        if (!drivingMode) toggleDriving()
        showNavBanner()
        showRouteCard(p, null)
        updateGaugeVisibility()
        pushRoute()
        // v3.9.0: سرویس پیش‌زمینه تا راهنما با صفحهٔ خاموش ادامه یابد (اعلان در اندروید ۱۳+ با اجازه)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            && !prefs.getBoolean("notif_asked", false)) {
            prefs.edit().putBoolean("notif_asked", true).apply()
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 43)
        }
        NavService.start(this, "به: " + (navDest?.title ?: ""))
        if (needReroute) computeRoute(fitCamera = false, reroute = true) else onNavLocation(here)
        followUser()
    }

    private fun endNavigation(stopVoice: Boolean = true) {
        navActive = false
        NavService.stop(this)
        NavCarry.clear()
        plan = null; tracker = null; plans = emptyList()
        navDest = null; navOrigin = null
        pushRoute()
        routeCard?.let { overlay.removeView(it) }
        routeCard = null; navInfo = null; navTime = null; navMeta = null; navThen = null; navAlts = false
        liftBottomWidgets()
        navBanner?.let { overlay.removeView(it) }
        navBanner = null; navBannerIcon = null
        topBar.visibility = View.VISIBLE
        // «به مقصد رسیدید» با پایان مسیریابی بریده نمی‌شود
        voice.stop(keepArrival = !stopVoice)
        navMuteButton = null
        updateGaugeVisibility()
        if (pinned != null) clearPlace()
        followSuspended = false
    }

    private fun showNavBanner() {
        navBanner?.let { overlay.removeView(it) }
        val b = LinearLayout(this)
        b.orientation = LinearLayout.VERTICAL
        b.layoutDirection = View.LAYOUT_DIRECTION_RTL
        // v3.6.0: بنر تازه — آیکن بزرگ مانور (Canvas) + فاصلهٔ درشت + متن دستور (همان s.text) + دکمهٔ صدا
        // v3.6.2: بنر با گرادیان رنگ تأکید (مثل تابلوی راهنما)، متن روی تأکید، سایهٔ درشت
        // v3.7.0: رنگ‌های بنر از تم (فیروزه‌ای روز، شیشه‌ای شب)؛ تم‌های قدیمی همان گرادیان accent
        val acc = Color.parseColor(theme.accent)
        val onAcc = Color.parseColor(theme.bannerText ?: theme.onAccent)
        val g0 = theme.bannerStart?.let { Color.parseColor(it) } ?: acc
        val g1 = theme.bannerEnd?.let { Color.parseColor(it) } ?: blend(acc, Color.BLACK, 0.28f)
        b.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(g0, g1)).apply {
            cornerRadius = dp(26).toFloat()
            theme.bannerBorder?.let { setStroke(dp(1), Color.parseColor(it)) } }
        b.elevation = dp(14).toFloat()
        b.setPadding(dp(14), dp(12), dp(14), dp(12))
        val land = landscapeNow()
        val icon = ManeuverIconView(this)
        icon.bg = theme.iconBg?.let { Color.parseColor(it) } ?: Color.argb(46, Color.red(onAcc), Color.green(onAcc), Color.blue(onAcc))
        icon.fg = theme.iconFg?.let { Color.parseColor(it) } ?: onAcc
        icon.contentDescription = "نماد مانور بعدی"
        val main = TextView(this)
        main.textSize = if (land) 18f else 16f
        main.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        main.setTextColor(theme.bannerText2?.let { Color.parseColor(it) } ?: onAcc)
        main.maxLines = 2
        if (theme.bannerText2 == null) main.alpha = 0.92f
        val sub = TextView(this)
        sub.textSize = if (land) 30f else 26f
        sub.setTextColor(onAcc)
        sub.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        sub.maxLines = 1
        sub.includeFontPadding = false
        // v3.5.0: دکمهٔ بی‌صدا/باصدا (v3.6.0: هدف لمسی ۴۸dp)؛ متن دستور بنر تغییر نمی‌کند
        val mute = TextView(this)
        mute.gravity = Gravity.CENTER
        mute.textSize = 18f
        // v3.7.1: در طرح «فیروزه و زر» دکمهٔ صدا هم دایرهٔ طلایی است
        val muteBg = theme.iconBg?.let { Color.parseColor(it) }?.takeIf { Color.alpha(it) > 0 }
            ?: Color.argb(46, Color.red(onAcc), Color.green(onAcc), Color.blue(onAcc))
        mute.background = roundedBg(muteBg, 24f, 0, 0f)
        mute.setOnClickListener { toggleMute() }
        navMuteButton = mute
        refreshMuteButton()
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(sub); col.addView(main)
        val rowB = LinearLayout(this)
        rowB.orientation = LinearLayout.HORIZONTAL
        rowB.gravity = Gravity.CENTER_VERTICAL
        rowB.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val isz = if (land) 84 else 72
        rowB.addView(icon, LinearLayout.LayoutParams(dp(isz), dp(isz)))
        rowB.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12); marginEnd = dp(8) })
        rowB.addView(mute, LinearLayout.LayoutParams(dp(48), dp(48)))
        b.addView(rowB)
        // v3.7.0: بنر + چیپ «سپس …» (مانور بعد از بعدی) زیر آن، سمت راست
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.layoutDirection = View.LAYOUT_DIRECTION_RTL
        outer.clipToPadding = false
        outer.setPadding(0, 0, 0, dp(10))
        outer.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val then = TextView(this)
        then.textSize = 14f
        then.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        then.setTextColor(Color.parseColor(theme.chipText ?: theme.uiText))
        then.maxLines = 1
        then.ellipsize = android.text.TextUtils.TruncateAt.END
        then.gravity = Gravity.CENTER_VERTICAL
        then.minHeight = dp(40)
        then.setPadding(dp(16), dp(6), dp(16), dp(6))
        then.background = roundedBg(Color.parseColor(theme.chipBg ?: theme.card), 20f, Color.parseColor(theme.divider), 1f)
        then.elevation = dp(6).toFloat()
        then.visibility = View.GONE
        outer.addView(then, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8); gravity = Gravity.START; marginStart = dp(4) })
        val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP)
        lp.setMargins(sideInset + dp(12), topInset + dp(10), sideInset + dp(12), 0)
        if (landscapeNow()) { lp.width = dp(520); lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }
        overlay.addView(outer, lp)
        navBanner = outer; navBannerMain = main; navBannerSub = sub; navBannerIcon = icon; navThen = then
        updateNavBanner(null)
    }

    private fun updateNavBanner(u: RouteTracker.Update?) {
        val p = plan ?: return
        val steps = p.steps
        val idx = u?.nextStepIndex ?: steps.indexOfFirst { it.maneuver != Maneuver.DEPART }.coerceAtLeast(0)
        val s = steps.getOrNull(idx) ?: return
        navBannerMain?.text = s.text
        navBannerIcon?.set(s.maneuver, s.exit)
        val d = u?.distanceToNextM ?: (s.atM)
        val off = u?.offRoute == true
        navBannerSub?.text = if (off) "خارج از مسیر — در حال مسیریابی دوباره" else Instructions.spokenDistance(d)
        navBannerSub?.textSize = if (off) 16f else if (landscapeNow()) 30f else 26f
        navInfo?.text = summary(p, u?.remainingM)
        if (navTime != null) setEta(p, u?.remainingM)
        // v3.7.0: «سپس …» با همان متن دستور گام بعدی (منطق دستورها بدون تغییر)
        val nx = steps.getOrNull(idx + 1)
        val th = navThen
        if (th != null) {
            if (!off && nx != null && nx.maneuver != Maneuver.ARRIVE && s.maneuver != Maneuver.ARRIVE) {
                th.text = "سپس " + nx.text
                th.visibility = View.VISIBLE
            } else th.visibility = View.GONE
        }
    }

    private fun onNavLocation(loc: Location) {
        val t = tracker ?: return
        // v3.5: موقعیت شبکه‌ای/نادقیق (>۸۰m) برای راهنمایی و بازمسیریابی به کار نمی‌رود
        val acc = if (loc.hasAccuracy()) loc.accuracy.toDouble() else 20.0
        if (acc > 80.0) return
        val u = t.onLocation(loc.latitude, loc.longitude, acc)
        updateNavBanner(u)
        if (u.arrived) {
            speak(SpeechCue.arrived(t.destSide))
            toast("به مقصد رسیدید")
            endNavigation(stopVoice = false)
            return
        }
        u.cue?.let { speak(it) }
        val now = SystemClock.elapsedRealtime()
        if (u.offRoute && now - lastRerouteMs > 8000) {
            lastRerouteMs = now
            computeRoute(fitCamera = false, reroute = true)
        }
    }

    private fun ensureTts() {
        if (tts != null) return
        tts = TextToSpeech(applicationContext) { status ->
            val t = tts ?: return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) {
                val r = t.setLanguage(Locale("fa", "IR"))
                ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            }
            runOnUiThread {
                // v3.5.0: در حالت «سخنگو» نبودِ TTS فارسی فقط نام خیابان را حذف می‌کند
                val needTts = voiceMode() == VoicePrompter.MODE_TTS || (voiceMode() != VoicePrompter.MODE_MUTE && !voice.clipsAvailable)
                if (!ttsReady && !ttsWarned && needTts) {
                    ttsWarned = true
                    toast("صدای فارسی روی این دستگاه نصب نیست؛ دستورها فقط نوشته می‌شوند")
                }
            }
        }
    }

    /** v3.5.0: همهٔ اعلان‌ها از صف VoicePrompter (کلیپ/TTS/بی‌صدا طبق voice_mode) */
    private fun speak(cue: SpeechCue) = voice.speak(cue)

    private fun setVoiceMode(m: String) {
        val cur = voiceMode()
        if (cur != VoicePrompter.MODE_MUTE) prefs.edit().putString("voice_mode_last", cur).apply()
        prefs.edit().putString("voice_mode", m).apply()
        if (m == VoicePrompter.MODE_MUTE) voice.stop()
        if (m == VoicePrompter.MODE_TTS) { ttsWarned = false; ensureTts() }
        refreshMuteButton()
    }

    private fun toggleMute() {
        if (voiceMode() == VoicePrompter.MODE_MUTE)
            setVoiceMode(prefs.getString("voice_mode_last", VoicePrompter.MODE_CLIPS) ?: VoicePrompter.MODE_CLIPS)
        else setVoiceMode(VoicePrompter.MODE_MUTE)
    }

    private fun refreshMuteButton() {
        val b = navMuteButton ?: return
        val muted = voiceMode() == VoicePrompter.MODE_MUTE
        b.text = if (muted) "🔇" else "🔊"
        b.contentDescription = if (muted) "راهنمای صوتی خاموش است؛ برای روشن کردن لمس کنید" else "راهنمای صوتی روشن است؛ برای بی‌صدا کردن لمس کنید"
    }

    /** دکمهٔ «آزمایش صدا»: «دویست متر دیگر، به چپ بپیچید» */
    private fun testVoice() {
        ensureTts()
        if (voiceMode() == VoicePrompter.MODE_MUTE) { toast("راهنمای صوتی بی‌صداست"); return }
        val step = ir.mahdi.irannav.route.Step(Maneuver.LEFT, "", 200.0, 0.0, 0.0, 0.0)
        voice.stop()
        speak(SpeechCue.maneuver(step, 200.0))
    }

    /** v3.5.0: هشدار صوتی سرعت بیش از حد (حین راهنمایی؛ ۳ fix پیاپی بالای محدودیت+۷، حداکثر هر ۳۰ ثانیه) */
    private fun overspeedCheck() {
        val lim = currentLimit
        overspeedFixes = if (navActive && lim in 30..130 && speedKmh > lim + 7) overspeedFixes + 1 else 0
        val now = SystemClock.elapsedRealtime()
        if (overspeedFixes >= 3 && now - lastOverspeedMs > 30_000) {
            lastOverspeedMs = now
            speak(SpeechCue.overspeed(lim))
        }
    }

    // ---------------------------------------------------------------- دکمهٔ موقعیت من (v3.3)

    private var followSuspended = false
    private var followSuspendedAt = 0L
    private var movingFixes = 0
    private var manual2dAt = -1_000_000L

    /** v3.4.2: با حرکت خودرو (بیش از ۱۵ km/h در ۳ fix پیاپی) نما خودکار سه‌بعدی و دنبال‌کننده می‌شود،
     *  مگر کاربر در ۲ دقیقهٔ اخیر خودش نمای دوبعدی را انتخاب کرده باشد. تنظیم «سه‌بعدی خودکار» (auto_3d). */
    private fun autoDrivingCheck() {
        movingFixes = if (speedKmh > 15.0) movingFixes + 1 else 0
        if (drivingMode || movingFixes < 3 || !prefs.getBoolean("auto_3d", true)) return
        if (SystemClock.elapsedRealtime() - manual2dAt < 120_000) return
        if (followSuspended && !navActive) return
        drivingMode = true
        applyDrivingUi()
        lastFollowMs = 0L
    }
    private lateinit var myLocButton: FrameLayout

    /** نمای دوبعدی از بالا روی موقعیت فعلی؛ در افقی (همیشه رانندگی) دنبال‌کردن دوباره روشن می‌شود. */
    private fun showMyLocation() {
        val m = map ?: return
        val loc = lastLocation
        if (loc == null) { toast("موقعیت هنوز پیدا نشده"); return }
        followSuspended = false
        if (landscapeNow() || navActive) { lastFollowMs = 0L; followUser(); return }
        if (drivingMode) {
            drivingMode = false
            manual2dAt = SystemClock.elapsedRealtime()
            prefs.edit().putBoolean("driving_mode_port", false).apply()
            applyDrivingUi()
        }
        m.animateCamera(CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder().target(LatLng(loc.latitude, loc.longitude)).zoom(16.0).tilt(0.0).bearing(0.0).build()), 900)
    }


    // ---------------------------------------------------------------- settings panel

    private fun openSettings() {
        if (settingsOverlay != null) return
        val scrim = FrameLayout(this)
        scrim.setBackgroundColor(Color.parseColor("#80000000"))
        scrim.setOnClickListener { closeSettings() }

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        // v3.6.0: تنظیمات در عمودی = bottom sheet با دستگیره؛ در افقی کارت شناور
        if (landscape) styleCard(card, 26f)
        else { card.background = sheetBg(Color.parseColor(theme.card), 28f, Color.parseColor(theme.divider)); card.elevation = dp(16).toFloat() }
        card.setPadding(dp(20), dp(10), dp(20), dp(14) + if (landscape) 0 else bottomInset)
        card.setOnClickListener { }
        if (!landscape) {
            val handle = View(this)
            handle.background = roundedBg(Color.parseColor(theme.uiTextDim), 3f, 0, 0f)
            handle.alpha = 0.45f
            card.addView(handle, LinearLayout.LayoutParams(dp(40), dp(5)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(8) })
        }

        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val title = TextView(this)
        title.text = "تنظیمات"
        title.setTextColor(Color.parseColor(theme.uiText))
        title.textSize = 22f
        title.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val close = ImageView(this)
        close.setImageResource(R.drawable.ic_close)
        close.setColorFilter(Color.parseColor(theme.uiTextDim))
        close.setPadding(dp(8), dp(8), dp(8), dp(8))
        close.setOnClickListener { closeSettings() }
        close.contentDescription = "بستن تنظیمات"
        header.addView(close, LinearLayout.LayoutParams(dp(48), dp(48)))
        card.addView(header)

        val sub = TextView(this)
        sub.text = "تم را انتخاب کن؛ نقشه بلافاصله با همان پالت بازسازی می‌شود."
        sub.setTextColor(Color.parseColor(theme.uiTextDim))
        sub.textSize = 12f
        sub.setPadding(0, dp(4), 0, dp(10))
        card.addView(sub)

        for (t in Themes.ALL) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.layoutDirection = View.LAYOUT_DIRECTION_RTL
            val selected = t.id == theme.id
            // v3.6.0: هر تم یک کارت پیش‌نمایش با رنگ‌های خودش
            row.background = roundedBg(Color.parseColor(t.card), 18f,
                if (selected) Color.parseColor(t.accent) else Color.parseColor(t.divider), if (selected) 2f else 1f)
            row.elevation = dp(if (selected) 4 else 1).toFloat()
            row.minimumHeight = dp(64)
            row.setPadding(dp(12), dp(10), dp(12), dp(10))

            val swatch = View(this)
            swatch.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                colors = intArrayOf(Color.parseColor(t.background), Color.parseColor(t.roadFill["primary"]!!), Color.parseColor(t.accent))
                gradientType = GradientDrawable.SWEEP_GRADIENT
                setStroke(dp(1), Color.parseColor(t.glassBorder))
            }
            row.addView(swatch, LinearLayout.LayoutParams(dp(40), dp(40)))

            val txtCol = LinearLayout(this)
            txtCol.orientation = LinearLayout.VERTICAL
            txtCol.setPadding(dp(12), 0, dp(8), 0)
            val nm = TextView(this)
            nm.text = t.nameFa + if (selected) "  ✓" else ""
            nm.setTextColor(Color.parseColor(t.uiText))
            nm.textSize = 14.5f
            nm.setTypeface(resources.getFont(R.font.vazirmatn_bold))
            val st = TextView(this)
            st.text = t.subtitleFa
            st.setTextColor(Color.parseColor(t.uiTextDim))
            st.textSize = 11.5f
            txtCol.addView(nm)
            txtCol.addView(st)
            row.addView(txtCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            row.setOnClickListener {
                closeSettings()
                if (t.id != theme.id) selectTheme(t)
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(6)
            card.addView(row, lp)
        }

        // v3.5.0: راهنمای صوتی — سخنگو (پیش‌فرض) / صدای گوشی / بی‌صدا + آزمایش صدا
        val vTitle = TextView(this)
        vTitle.text = "راهنمای صوتی"
        vTitle.setTextColor(Color.parseColor(theme.uiText))
        vTitle.textSize = 15f
        vTitle.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        vTitle.setPadding(0, dp(14), 0, dp(2))
        card.addView(vTitle)
        val vRow = LinearLayout(this)
        vRow.orientation = LinearLayout.HORIZONTAL
        // v3.6.0: حالت Piper از تنظیمات حذف شد (فایل‌هایش جایگزین می‌مانند؛ مقدار قدیمی "piper" هنوز کار می‌کند)
        val modes = listOf(VoicePrompter.MODE_CLIPS to "سخنگوی زن (پیش‌فرض)", VoicePrompter.MODE_MALE to "سخنگوی مرد (OsmAnd)", VoicePrompter.MODE_TTS to "صدای گوشی", VoicePrompter.MODE_MUTE to "بی‌صدا")
        val modeViews = ArrayList<TextView>()
        fun paintModes() {
            val cur = voiceMode()
            for ((i, v) in modeViews.withIndex()) {
                val sel = modes[i].first == cur
                v.text = modes[i].second + if (sel) " ✓" else ""
                v.setTextColor(if (sel) Color.parseColor("#1A1622") else Color.parseColor(theme.uiText))
                v.background = if (sel) roundedBg(Color.parseColor(theme.accent), 14f, Color.parseColor(theme.glassBorder), 1f)
                else roundedBg(Color.parseColor(theme.glass), 14f, Color.parseColor(theme.glassBorder), 1f)
                v.contentDescription = "حالت صدا: " + modes[i].second + if (sel) "، انتخاب‌شده" else ""
            }
        }
        for ((i, md) in modes.withIndex()) {
            val v = TextView(this)
            v.gravity = Gravity.CENTER
            v.textSize = 13.5f
            v.setTypeface(resources.getFont(R.font.vazirmatn_bold))
            v.setPadding(dp(4), dp(9), dp(4), dp(9))
            v.minHeight = dp(48)
            v.setOnClickListener { setVoiceMode(md.first); paintModes() }
            modeViews += v
            vRow.addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (i > 0) marginStart = dp(6) })
        }
        paintModes()
        card.addView(vRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        val test = TextView(this)
        test.text = "آزمایش صدا"
        test.gravity = Gravity.CENTER
        test.textSize = 14f
        test.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        test.setTextColor(Color.parseColor(theme.uiText))
        test.background = roundedBg(Color.parseColor(theme.glass), 16f, Color.parseColor(theme.accent), 1f)
        test.setPadding(dp(12), dp(10), dp(12), dp(10))
        test.contentDescription = "آزمایش صدا: پخش یک دستور نمونه"
        test.setOnClickListener { testVoice() }
        card.addView(test, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

        val offline = TextView(this)
        offline.text = "مدیریت نقشه‌های آفلاین ۳۱ استان"
        offline.textSize = 14.5f
        offline.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        offline.gravity = Gravity.CENTER
        offline.setTextColor(Color.parseColor("#1A1622"))
        offline.background = roundedBg(Color.parseColor(theme.accent), 16f, Color.parseColor(theme.glassBorder), 1f)
        offline.setPadding(dp(12), dp(11), dp(12), dp(11))
        offline.setOnClickListener {
            closeSettings()
            startActivity(android.content.Intent(this, OfflineMapsActivity::class.java))
        }
        card.addView(offline, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })

        val about = TextView(this)
        about.text = "موتور نقشه: MapLibre Native (OpenGL ES 2) · کاشی‌های برداری واقعی MBTiles آفلاین\nداده‌های نقشه © مشارکت‌کنندگان OpenStreetMap (ODbL)"
        about.setTextColor(Color.parseColor(theme.uiTextDim))
        about.textSize = 11f
        about.setLineSpacing(dp(2).toFloat(), 1f)
        about.setPadding(0, dp(12), 0, dp(2))
        card.addView(about)

        val cardLp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            marginStart = dp(10); marginEnd = dp(10)
            bottomMargin = if (landscape) bottomInset + dp(10) else 0
            if (!landscape) { marginStart = 0; marginEnd = 0 }
        }
        // v3.1: در افقی ۱۰۲۴×۶۰۰ کارت بلندتر از صفحه می‌شد؛ داخل ScrollView و با پهنای محدود
        val scroll = ScrollView(this)
        scroll.isFillViewport = false
        scroll.addView(card)
        if (landscape) { cardLp.width = dp(560) }
        cardLp.topMargin = topInset + dp(10)
        card.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        scrim.addView(scroll, cardLp)
        overlay.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        settingsOverlay = scrim
    }

    private fun closeSettings() {
        settingsOverlay?.let { overlay.removeView(it) }
        settingsOverlay = null
    }

    private fun selectTheme(t: MapTheme) {
        theme = t
        prefs.edit().putString("theme_id", t.id).apply()
        applyThemeToUi()
        loadStyle()
    }

    // ---------------------------------------------------------------- UI construction

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun sp(v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private fun roundedBg(color: Int, radiusDp: Float, strokeColor: Int, strokeDp: Float = 0f): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * resources.displayMetrics.density
            setColor(color)
            if (strokeDp > 0f) setStroke((strokeDp * resources.displayMetrics.density).toInt().coerceAtLeast(1), strokeColor)
        }
    }

    /** v3.6.0: پس‌زمینهٔ bottom sheet (فقط گوشه‌های بالا گرد) */
    private fun sheetBg(color: Int, radiusDp: Float, strokeColor: Int): GradientDrawable {
        val r = radiusDp * resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            setColor(color)
            setStroke((resources.displayMetrics.density).toInt().coerceAtLeast(1), strokeColor)
        }
    }

    /** v3.6.0: کارت گوشه‌گرد با سایه (elevation) از سیستم رنگ تم */
    private fun styleCard(v: View, radiusDp: Float = 24f) {
        v.background = roundedBg(Color.parseColor(theme.card), radiusDp, Color.parseColor(theme.divider), 1f)
        v.elevation = dp(theme.elevationDp.toInt()).toFloat()
    }

    /** v3.6.0: کارت پایین در حالت عمودی به شکل bottom sheet (لبهٔ پایین، گوشه‌های بالا گرد، دستگیره)؛ در افقی کارت شناور */
    private fun attachSheet(card: LinearLayout, landscapeWidthDp: Int) {
        if (landscapeNow()) {
            styleCard(card, 24f)
            val lp = FrameLayout.LayoutParams(dp(landscapeWidthDp), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            lp.setMargins(dp(12), 0, dp(12), bottomInset + dp(12))
            overlay.addView(card, lp)
            return
        }
        card.background = sheetBg(Color.parseColor(theme.card), 28f, Color.parseColor(theme.divider))
        card.elevation = dp(16).toFloat()
        val handle = View(this)
        handle.background = roundedBg(Color.parseColor(theme.uiTextDim), 3f, 0, 0f)
        handle.alpha = 0.45f
        card.addView(handle, 0, LinearLayout.LayoutParams(dp(40), dp(5)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(10) })
        card.setPadding(sideInset + dp(20), dp(10), sideInset + dp(20), bottomInset + dp(16))
        overlay.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        card.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> if (v.parent != null) liftBottomWidgets() }
    }

    /** v3.6.0: دکمه‌های پایین (موقعیت من، ثبت سریع، رانندگی، سرعت‌سنج) بالای bottom sheet می‌روند تا پوشیده نشوند */
    private fun liftBottomWidgets() {
        if (!::driveButton.isInitialized) return
        val sheet = listOfNotNull(routeCard, placeCard as? LinearLayout).filter { it.parent != null }
        val h = if (landscapeNow()) 0 else (sheet.maxOfOrNull { it.height } ?: 0)
        val lift = if (h > 0) -(h - bottomInset).coerceAtLeast(0).toFloat() else 0f
        for (v in listOf<View>(driveButton, recordWrap, myLocButton, gauge, attribution)) v.animate().translationY(lift).setDuration(180).start()
    }

    /** کپسول تیرهٔ نیمه‌شفاف برای برچسب‌های شناور روی نقشه (در هر دو تم شب و روز خوانا) */
    private fun labelCapsule(): GradientDrawable = roundedBg(LABEL_CAPSULE, 12f, LABEL_CAPSULE_BORDER, 0.8f)

    private fun blend(base: Int, overlay: Int, alpha: Float): Int {
        val r = (Color.red(base) * (1 - alpha) + Color.red(overlay) * alpha).toInt()
        val g = (Color.green(base) * (1 - alpha) + Color.green(overlay) * alpha).toInt()
        val b = (Color.blue(base) * (1 - alpha) + Color.blue(overlay) * alpha).toInt()
        return Color.argb(255, r, g, b)
    }

    private fun tintedIcon(resId: Int, color: Int, sizeDp: Int): ImageView {
        val iv = ImageView(this)
        iv.setImageResource(resId)
        iv.setColorFilter(color)
        iv.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        return iv
    }

    private fun buildUi() {
        root = FrameLayout(this)
        root.setBackgroundColor(Color.parseColor(theme.background))

        mapView = MapView(this)
        root.addView(mapView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        overlay = FrameLayout(this)
        overlay.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // —— نوار بالا: قرص شیشه‌ای نام خیابان + دکمهٔ سه‌بعدی + تنظیمات
        topBar = LinearLayout(this)
        topBar.orientation = LinearLayout.HORIZONTAL
        topBar.gravity = Gravity.CENTER_VERTICAL
        topBar.layoutDirection = View.LAYOUT_DIRECTION_RTL

        pill = LinearLayout(this)
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.layoutDirection = View.LAYOUT_DIRECTION_RTL
        pill.setPadding(dp(14), 0, dp(14), 0)
        val searchIcon = tintedIcon(R.drawable.ic_search, Color.parseColor(theme.accent), 20)
        pill.addView(searchIcon)
        val titleCol = LinearLayout(this)
        titleCol.orientation = LinearLayout.VERTICAL
        titleCol.setPadding(dp(10), 0, 0, 0)
        streetCaption = TextView(this)
        streetCaption.text = "کجا می‌روید؟ · مسیریاب آفلاین"
        streetCaption.textSize = 10f
        streetCaption.setTextColor(Color.parseColor(theme.uiTextDim))
        streetTitle = TextView(this)
        streetTitle.text = "در حال یافتن موقعیت…"
        streetTitle.textSize = 15.5f
        streetTitle.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        streetTitle.setTextColor(Color.parseColor(theme.uiText))
        streetTitle.maxLines = 1
        titleCol.addView(streetCaption)
        titleCol.addView(streetTitle)
        pill.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        pill.background = roundedBg(Color.parseColor(theme.card), 28f, Color.parseColor(theme.divider), 1f)
        topBar.addView(pill, LinearLayout.LayoutParams(0, dp(56), 1f))
        pill.isClickable = true
        pill.contentDescription = "جستجوی مکان"
        pill.setOnClickListener { openSearch() }

        modeButton = FrameLayout(this)
        val modeIcon = tintedIcon(R.drawable.ic_layers, Color.parseColor(theme.accent), 23)
        // v3: آیکن دقیقاً وسط دایره (LinearLayout.LayoutParams داخل FrameLayout گرانش نداشت و آیکن به گوشه می‌رفت)
        modeButton.addView(modeIcon, FrameLayout.LayoutParams(dp(23), dp(23), Gravity.CENTER))
        modeButton.background = roundedBg(Color.parseColor(theme.glass), 27f, Color.parseColor(theme.glassBorder), 1f)
        modeButton.setOnClickListener { toggleDriving() }
        modeButton.contentDescription = "تغییر نمای نقشه: دوبعدی یا حالت رانندگی"
        val modeLp = LinearLayout.LayoutParams(dp(52), dp(52))
        modeLp.marginStart = dp(8)
        topBar.addView(modeButton, modeLp)

        settingsButton = FrameLayout(this)
        val setIcon = tintedIcon(R.drawable.ic_settings, Color.parseColor(theme.uiText), 22)
        settingsButton.addView(setIcon, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        settingsButton.background = roundedBg(Color.parseColor(theme.glass), 27f, Color.parseColor(theme.glassBorder), 1f)
        settingsButton.setOnClickListener { openSettings() }
        settingsButton.contentDescription = "تنظیمات"
        val setLp = LinearLayout.LayoutParams(dp(52), dp(52))
        setLp.marginStart = dp(8)
        topBar.addView(settingsButton, setLp)

        overlay.addView(topBar)

        // —— بنر هشدار
        alertBanner = LinearLayout(this)
        alertBanner.orientation = LinearLayout.HORIZONTAL
        alertBanner.gravity = Gravity.CENTER_VERTICAL
        alertBanner.layoutDirection = View.LAYOUT_DIRECTION_RTL
        alertBanner.setPadding(dp(14), dp(8), dp(14), dp(8))
        val warnIcon = tintedIcon(R.drawable.ic_warning, Color.parseColor(theme.danger), 18)
        alertBanner.addView(warnIcon)
        alertText = TextView(this)
        alertText.textSize = 12.5f
        alertText.setTextColor(Color.parseColor(theme.uiText))
        alertText.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        alertText.setPadding(dp(8), 0, 0, 0)
        alertBanner.addView(alertText)
        alertBanner.background = roundedBg(
            blend(Color.parseColor(theme.uiSurface), Color.parseColor(theme.danger), 0.28f),
            20f, Color.parseColor(theme.danger), 1f
        )
        alertBanner.visibility = View.GONE
        overlay.addView(alertBanner)

        // —— سرعت‌سنج
        gauge = SpeedometerView(this)
        gauge.visibility = View.GONE   // v3.6.0: پیش‌فرض پنهان؛ updateGaugeVisibility
        gauge.contentDescription = "سرعت‌سنج"
        overlay.addView(gauge)

        // —— دکمهٔ حالت رانندگی / سه‌بعدی
        driveButton = LinearLayout(this)
        driveButton.orientation = LinearLayout.HORIZONTAL
        driveButton.gravity = Gravity.CENTER
        driveButton.layoutDirection = View.LAYOUT_DIRECTION_RTL
        driveButton.setPadding(dp(16), 0, dp(16), 0)
        driveButtonIcon = tintedIcon(R.drawable.ic_layers, Color.parseColor(theme.accent), 19)
        driveButton.addView(driveButtonIcon)
        driveButtonText = TextView(this)
        driveButtonText.textSize = 12.5f
        driveButtonText.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        driveButtonText.setPadding(dp(8), 0, 0, 0)
        driveButton.addView(driveButtonText)
        driveButton.setOnClickListener { toggleDriving() }
        overlay.addView(driveButton)

        // —— ثبت سریع
        recordWrap = LinearLayout(this)
        recordWrap.orientation = LinearLayout.VERTICAL
        recordWrap.gravity = Gravity.CENTER_HORIZONTAL
        recordWrap.layoutDirection = View.LAYOUT_DIRECTION_RTL
        recordButton = FrameLayout(this)
        val recIcon = tintedIcon(R.drawable.ic_camera, Color.parseColor("#1A1622"), 24)
        recordButton.addView(recIcon, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        recordButton.setOnClickListener { askQuickRecord() }
        recordButton.contentDescription = "ثبت سریع دوربین یا خطر در این نقطه"
        recordWrap.addView(recordButton)
        val recLabel = TextView(this)
        recLabel.text = "ثبت سریع"
        recLabel.textSize = 10.5f
        recLabel.setTypeface(resources.getFont(R.font.vazirmatn_bold))
        // v3.1: کپسول تیرهٔ نیمه‌شفاف زیر برچسب تا روی نام خیابان‌ها (تم شب و روز) همیشه خوانا بماند
        recLabel.setPadding(dp(9), dp(2), dp(9), dp(3))
        recLabel.gravity = Gravity.CENTER
        recLabel.setTextColor(LABEL_TEXT)
        recLabel.background = labelCapsule()
        recordWrap.addView(recLabel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(5) })
        overlay.addView(recordWrap)

        // —— موقعیت من (v3.3): نمای دوبعدی روی موقعیت فعلی
        myLocButton = FrameLayout(this)
        val myIcon = tintedIcon(R.drawable.ic_my_location, Color.parseColor(theme.accent), 24)
        myLocButton.addView(myIcon, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        myLocButton.background = roundedBg(Color.parseColor(theme.glass), 27f, Color.parseColor(theme.glassBorder), 1f)
        myLocButton.contentDescription = "موقعیت من"
        myLocButton.setOnClickListener { showMyLocation() }
        overlay.addView(myLocButton)

        // —— اعتبار داده
        attribution = TextView(this)
        attribution.text = "© OpenStreetMap"
        attribution.textSize = 9f
        attribution.setTextColor(LABEL_TEXT)
        attribution.alpha = 0.85f
        attribution.setPadding(dp(7), dp(1), dp(7), dp(2))
        attribution.background = labelCapsule()
        overlay.addView(attribution)

        applyThemeToUi()
        applyDrivingUi()
        layoutWidgets()
    }

    private var uiAttached = false

    private fun applyThemeToUi() {
        if (!::overlay.isInitialized) return
        root.setBackgroundColor(Color.parseColor(theme.background))
        pill.background = roundedBg(Color.parseColor(theme.card), 28f, Color.parseColor(theme.divider), 1f)
        modeButton.background = roundedBg(Color.parseColor(theme.glass), 28f, Color.parseColor(theme.divider), 1f)
        settingsButton.background = roundedBg(Color.parseColor(theme.glass), 28f, Color.parseColor(theme.divider), 1f)
        // v3.6.0: سایهٔ یکسان برای FABها و نوار جستجو
        for (v in listOf<View>(pill, modeButton, settingsButton, myLocButton, recordButton, driveButton)) v.elevation = dp(6).toFloat()
        myLocButton.background = roundedBg(Color.parseColor(theme.glass), 28f, Color.parseColor(theme.divider), 1f)
        (myLocButton.getChildAt(0) as? ImageView)?.setColorFilter(Color.parseColor(theme.accent))
        alertBanner.background = roundedBg(
            blend(Color.parseColor(theme.uiSurface), Color.parseColor(theme.danger), 0.28f),
            20f, Color.parseColor(theme.danger), 1f
        )
        streetTitle.setTextColor(Color.parseColor(theme.uiText))
        streetCaption.setTextColor(Color.parseColor(theme.uiTextDim))
        alertText.setTextColor(Color.parseColor(theme.uiText))
        gauge.accent = Color.parseColor(theme.accent)
        gauge.danger = Color.parseColor(theme.danger)
        gauge.glass = Color.parseColor(theme.card)
        gauge.glassBorder = Color.parseColor(theme.divider)
        gauge.elevation = dp(8).toFloat()
        gauge.textColor = Color.parseColor(theme.uiText)
        gauge.textDim = Color.parseColor(theme.uiTextDim)
        gauge.invalidate()

        recordButton.background = roundedBg(Color.parseColor(theme.accent), 34f, Color.parseColor("#22FFFFFF"), 1f)
        if (::recordWrap.isInitialized) {
            (recordWrap.getChildAt(1) as? TextView)?.setTextColor(LABEL_TEXT)
        }
        attribution.setTextColor(LABEL_TEXT)
        // آیکن‌ها
        (pill.getChildAt(0) as? ImageView)?.setColorFilter(Color.parseColor(theme.accent))
        (modeButton.getChildAt(0) as? ImageView)?.setColorFilter(Color.parseColor(theme.accent))
        (settingsButton.getChildAt(0) as? ImageView)?.setColorFilter(Color.parseColor(theme.uiText))
        (alertBanner.getChildAt(0) as? ImageView)?.setColorFilter(Color.parseColor(theme.danger))
        (recordButton.getChildAt(0) as? ImageView)?.setColorFilter(Color.parseColor(theme.onAccent))
        applyDrivingUi()
        applySystemBarAppearance()
    }

    private fun applySystemBarAppearance() {
        // پیش از setContentView دکور وجود ندارد و window.insetsController روی اندروید ۱۵ NPE می‌دهد.
        val decor = window.peekDecorView() ?: return
        if (!decor.isAttachedToWindow && !uiAttached) {
            decor.post { runCatching { applySystemBarAppearance() } }
            return
        }
        runCatching {
            val light = !theme.isDark
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val controller = decor.windowInsetsController ?: return
                val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                controller.setSystemBarsAppearance(if (light) mask else 0, mask)
            } else {
                @Suppress("DEPRECATION")
                var flags = decor.systemUiVisibility
                flags = if (light) flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR else flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
                @Suppress("DEPRECATION")
                decor.systemUiVisibility = flags
            }
        }
    }

    private fun applyInsetsListener() {
        root.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                topInset = bars.top
                bottomInset = bars.bottom
                sideInset = Math.max(bars.left, bars.right)
            } else {
                @Suppress("DEPRECATION")
                topInset = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottomInset = insets.systemWindowInsetBottom
                // v3.1: روی API 27 (مانیتور افقی) نوار ناوبری ممکن است کنار صفحه باشد
                @Suppress("DEPRECATION")
                sideInset = Math.max(insets.systemWindowInsetLeft, insets.systemWindowInsetRight)
            }
            layoutWidgets()
            insets
        }
        root.requestApplyInsets()
    }

    private fun layoutWidgets() {
        if (!::topBar.isInitialized) return
        val side = sideInset + dp(12)

        // نوار بالا
        val tb = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = topInset + dp(10)
            marginStart = if (landscape) sideInset + dp(16) else side
            marginEnd = if (landscape) sideInset + dp(16) else side
        }
        topBar.layoutParams = tb

        // v3: لوگو/اتریبیوشن/قطب‌نمای MapLibre بالای نوار ژست و زیر نوار بالا بمانند
        // v3.1: سرعت‌سنج گوشهٔ پایین-چپ است؛ لوگو و «i» را بالای آن می‌بریم تا زیرش پنهان نشوند
        val gaugeTop = if (landscape) dp(12 + 146) else dp(14 + 116)
        val gaugeSide = if (landscape) sideInset + dp(18) else side
        map?.uiSettings?.let { ui ->
            ui.setLogoMargins(gaugeSide + dp(4), 0, 0, bottomInset + gaugeTop + dp(6))
            ui.setAttributionMargins(gaugeSide + dp(92), 0, 0, bottomInset + gaugeTop + dp(6))
            ui.setCompassMargins(0, topInset + dp(76), sideInset + dp(14), 0)
        }

        // بنر هشدار
        val ab = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = topInset + if (landscape) dp(70) else dp(76)
        }
        alertBanner.layoutParams = ab

        if (landscape) {
            // —— چیدمان افقی خودرو (1024×600): دکمه‌های لمسی درشت کنار، سرعت‌سنج خوانا
            gauge.layoutParams = FrameLayout.LayoutParams(dp(146), dp(146)).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                bottomMargin = bottomInset + dp(12)
                marginEnd = sideInset + dp(18)
            }
            driveButton.layoutParams = FrameLayout.LayoutParams(dp(190), dp(58)).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                // v3.1: بالاتر از ثبت سریع (۶۸ + برچسب کپسولی ≈ ۳۰ + حاشیهٔ ۱۲) تا هم‌پوشانی نداشته باشد
                bottomMargin = bottomInset + dp(128)
                marginStart = sideInset + dp(18)
            }
            driveButtonText.textSize = 15f
            recordButton.layoutParams = LinearLayout.LayoutParams(dp(68), dp(68))
            (recordButton.getChildAt(0) as ImageView).layoutParams =
                FrameLayout.LayoutParams(dp(30), dp(30)).apply { gravity = Gravity.CENTER }
            recordWrap.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                bottomMargin = bottomInset + dp(12)
                marginStart = sideInset + dp(24)
            }
            (recordWrap.getChildAt(1) as TextView).textSize = 12f
            myLocButton.layoutParams = FrameLayout.LayoutParams(dp(58), dp(58)).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                bottomMargin = bottomInset + dp(198)
                marginStart = sideInset + dp(22)
            }
            attribution.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                bottomMargin = bottomInset + dp(2)
            }
            alertText.textSize = 15f
            streetTitle.textSize = 16.5f
            alertBanner.setPadding(dp(18), dp(10), dp(18), dp(10))
            (alertBanner.getChildAt(0) as ImageView).layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
        } else {
            // —— چیدمان عمودی گوشی: سرعت‌سنج گوشهٔ پایین چپ، ثبت سریع پایین راست، دکمهٔ رانندگی وسط
            gauge.layoutParams = FrameLayout.LayoutParams(dp(112), dp(116)).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                bottomMargin = bottomInset + dp(14)
                marginEnd = side
            }
            driveButton.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(56)).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                bottomMargin = bottomInset + dp(22)
            }
            driveButtonText.textSize = 12.5f
            recordButton.layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
            (recordButton.getChildAt(0) as ImageView).layoutParams =
                FrameLayout.LayoutParams(dp(26), dp(26)).apply { gravity = Gravity.CENTER }
            recordWrap.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                bottomMargin = bottomInset + dp(16)
                marginStart = side
            }
            (recordWrap.getChildAt(1) as TextView).textSize = 10.5f
            myLocButton.layoutParams = FrameLayout.LayoutParams(dp(56), dp(56)).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                bottomMargin = bottomInset + dp(122)
                marginStart = side + dp(4)
            }
            attribution.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                bottomMargin = bottomInset + dp(2)
            }
            alertText.textSize = 12.5f
            streetTitle.textSize = 15.5f
            alertBanner.setPadding(dp(14), dp(8), dp(14), dp(8))
            (alertBanner.getChildAt(0) as ImageView).layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
        }
        // تنظیمات ممکن است باز باشد؛ margins کارت را به‌روز کن
        settingsOverlay?.let { scrim ->
            (scrim as? ViewGroup)?.getChildAt(0)?.let { card ->
                (card.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                    // v3.6.0: در عمودی bottom sheet لبه‌به‌لبه
                    lp.marginStart = if (landscape) dp(10) else 0; lp.marginEnd = if (landscape) dp(10) else 0
                    lp.bottomMargin = if (landscape) bottomInset + dp(10) else 0
                    card.layoutParams = lp
                }
            }
        }
    }

    private companion object {
        val LABEL_TEXT = Color.parseColor("#FFFFFF")
        val LABEL_CAPSULE = Color.parseColor("#B3121019")        // ≈ ۷۰٪ تیره
        val LABEL_CAPSULE_BORDER = Color.parseColor("#26FFFFFF")
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
