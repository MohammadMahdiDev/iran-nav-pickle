package ir.mahdi.irannav

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import ir.mahdi.irannav.core.Camera
import ir.mahdi.irannav.core.CrashLogger
import ir.mahdi.irannav.core.DisplayMode
import ir.mahdi.irannav.core.Geo
import ir.mahdi.irannav.core.Hazard
import ir.mahdi.irannav.core.HazardAlert
import ir.mahdi.irannav.core.HazardWarning
import ir.mahdi.irannav.core.IrnavCodec
import ir.mahdi.irannav.core.IrnavMap
import ir.mahdi.irannav.core.LayoutKind
import ir.mahdi.irannav.core.LayoutMode
import ir.mahdi.irannav.core.LayoutSpec
import ir.mahdi.irannav.core.MapQuery
import ir.mahdi.irannav.core.ManualPointStore
import ir.mahdi.irannav.core.PersianFormat
import ir.mahdi.irannav.core.ProvinceCatalog
import ir.mahdi.irannav.core.ProvinceDownloader
import ir.mahdi.irannav.core.ProvinceInfo
import ir.mahdi.irannav.core.ProvinceStatus
import ir.mahdi.irannav.core.ProvinceStore
import ir.mahdi.irannav.core.SpeedSmoother
import ir.mahdi.irannav.core.ThemeKind
import ir.mahdi.irannav.core.ThemeLogic
import ir.mahdi.irannav.core.ThemeMode
import ir.mahdi.irannav.core.ThemePalette
import ir.mahdi.irannav.ui.IconDrawer
import ir.mahdi.irannav.ui.IconView
import ir.mahdi.irannav.ui.ProvincePanel
import ir.mahdi.irannav.ui.QuickRecordDialog
import ir.mahdi.irannav.ui.SettingsPanel
import ir.mahdi.irannav.ui.SpeedGaugeView
import ir.mahdi.irannav.ui.UiKit
import ir.mahdi.irannav.ui.VectorMapView
import java.io.File
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot

class DownloadState(val cancelled: AtomicBoolean = AtomicBoolean(false)) {
    @Volatile var done: Long = 0L
    @Volatile var total: Long = 0L
    @Volatile var error: String? = null
}

class MainActivity : Activity() {

    lateinit var prefs: SharedPreferences
    lateinit var provinceStore: ProvinceStore
    lateinit var manualStore: ManualPointStore

    var catalog: List<ProvinceInfo> = emptyList()
    var manifestBaseUrl: String = ProvinceCatalog.RELEASE_BASE
    var currentMap: IrnavMap? = null
    var activeMapId: String? = null
    var sampleMap: IrnavMap? = null

    var mapView: VectorMapView? = null
    var gaugeView: SpeedGaugeView? = null

    var palette: ThemePalette = ThemeLogic.NIGHT
    var layoutKind: LayoutKind = LayoutKind.CAR
    var spec: LayoutSpec = LayoutMode.spec(LayoutKind.CAR)

    var posLat: Double = 35.7430
    var posLon: Double = 51.3866
    var headingDeg: Double = 0.0
    var hasGpsFix: Boolean = false
    var speedSmooth: Double = 0.0
    var demoMode: Boolean = false

    private val smoother = SpeedSmoother()
    private var prevLoc: Location? = null
    private var locationListening = false

    val downloading = HashMap<String, DownloadState>()
    var activePanel: View? = null
    var provincePanel: ProvincePanel? = null
    var settingsPanel: SettingsPanel? = null

    private var root: FrameLayout? = null
    private var gpsPillText: TextView? = null
    private var satPillText: TextView? = null
    private var streetPillText: TextView? = null
    private var limitBadgeText: TextView? = null
    private var clockPillText: TextView? = null
    private var warningBox: LinearLayout? = null
    private var pitchButtonLabel: TextView? = null
    private var attributionText: TextView? = null

    var satCount: Int = 0
    var currentStreet: String = "خیابان ولیعصر"
    var currentLimit: Int = 60

    private val uiHandler = Handler(Looper.getMainLooper())
    private val clockRunnable = object : Runnable {
        override fun run() {
            updateClockAndTheme()
            uiHandler.postDelayed(this, 20_000L)
        }
    }

    private val locListener = object : LocationListener {
        override fun onLocationChanged(location: Location) = handleLocation(location)
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    private val gnssCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            var used = 0
            try {
                for (i in 0 until status.satelliteCount) {
                    if (status.usedInFix(i)) used++
                }
            } catch (_: Throwable) {
            }
            if (used != satCount) {
                satCount = used
                runOnUiThread { if (hasGpsFix) satPillText?.text = satPillLabel() }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashLogger.install(this)
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyImmersive()
        prefs = getSharedPreferences("iran_nav_prefs", MODE_PRIVATE)
        provinceStore = ProvinceStore(filesDir)
        manualStore = ManualPointStore(File(filesDir, "manual_points.json"))
        demoMode = prefs.getBoolean("demo_mode", false)
        loadCatalog()
        computeLayoutAndTheme()
        buildUi()
        applyInitialPosition()
        uiHandler.post(clockRunnable)
        if (hasLocationPermission()) startLocation() else requestPermissions(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOCATION
        )
        showCrashDialogIfAny()
    }

    private fun applyImmersive() {
        try {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
        } catch (_: Throwable) {
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersive()
        // اگر پنلی هنگام ری‌استارت باز مانده بود، وضعیت را تازه کنیم
        if (hasLocationPermission() && !locationListening) startLocation()
        updateStatusUi()
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(clockRunnable)
        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            lm?.unregisterGnssStatusCallback(gnssCallback)
        } catch (_: Throwable) {
        }
        stopLocation()
        for (st in downloading.values) st.cancelled.set(true)
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        computeLayoutAndTheme()
        buildUi()
    }

    // ------------------------------------------------------------ مجوز و GPS
    private fun hasLocationPermission(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOCATION) {
            if (hasLocationPermission()) {
                startLocation()
            } else {
                hasGpsFix = false
                updateStatusUi()
                Toast.makeText(this, "مجوز مکان داده نشد؛ نقشه در حالت نمایشی کار می‌کند", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun startLocation() {
        if (locationListening) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        try {
            var best: Location? = null
            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                val enabled = try { lm.isProviderEnabled(provider) } catch (_: Throwable) { false }
                if (enabled) {
                    try {
                        lm.requestLocationUpdates(provider, 1000L, 0f, locListener)
                        locationListening = true
                    } catch (_: Throwable) {
                    }
                    try {
                        val last = lm.getLastKnownLocation(provider)
                        if (last != null && (best == null || last.time > best.time)) best = last
                    } catch (_: Throwable) {
                    }
                }
            }
            try {
                lm.registerGnssStatusCallback(gnssCallback, Handler(Looper.getMainLooper()))
            } catch (_: Throwable) {
            }
            if (best != null) {
                val age = System.currentTimeMillis() - best.time
                if (age < 30 * 60 * 1000L) handleLocation(best)
            }
        } catch (_: Throwable) {
        }
    }

    private fun stopLocation() {
        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
            lm.removeUpdates(locListener)
        } catch (_: Throwable) {
        }
        locationListening = false
    }

    private fun handleLocation(loc: Location) {
        if (demoMode) return
        val lat = loc.latitude
        val lon = loc.longitude
        if (!lat.isFinite() || !lon.isFinite()) return
        val rawKmh = if (loc.hasSpeed() && loc.speed.isFinite() && loc.speed >= 0f) {
            loc.speed * 3.6
        } else {
            val prev = prevLoc
            if (prev != null && loc.time > prev.time) {
                val d = Geo.distanceMeters(prev.latitude, prev.longitude, lat, lon)
                d / ((loc.time - prev.time) / 1000.0) * 3.6
            } else 0.0
        }
        val now = System.currentTimeMillis()
        speedSmooth = smoother.onSample(rawKmh, now)
        val heading = if (loc.hasBearing() && (loc.hasSpeed() && loc.speed > 0.8f)) {
            loc.bearing.toDouble()
        } else {
            val prev = prevLoc
            if (prev != null) {
                val d = Geo.distanceMeters(prev.latitude, prev.longitude, lat, lon)
                if (d > 2.0) Geo.bearingDegrees(prev.latitude, prev.longitude, lat, lon) else headingDeg
            } else headingDeg
        }
        prevLoc = loc
        posLat = lat
        posLon = lon
        headingDeg = ((heading % 360.0) + 360.0) % 360.0
        hasGpsFix = true
        runOnUiThread {
            mapView?.updatePosition(posLat, posLon, headingDeg, speedSmooth)
            gaugeView?.let { it.speedKmh = speedSmooth; it.statusText = "" }
            updateStatusUi()
            refreshContextInfo()
            refreshWarnings()
            ensureMapForPosition()
        }
    }

    // ------------------------------------------------------------ کاتالوگ و نقشه
    private fun loadCatalog() {
        try {
            val asset = assets.open("provinces.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            catalog = ProvinceCatalog.parseProvinces(asset)
        } catch (_: Throwable) {
            catalog = emptyList()
        }
        val cached = provinceStore.readCatalogCache()
        if (cached != null) {
            try {
                val m = ProvinceCatalog.parseManifest(cached)
                if (m.provinces.size == ProvinceCatalog.EXPECTED_PROVINCE_COUNT) {
                    catalog = m.provinces
                    if (m.baseUrl.isNotBlank()) manifestBaseUrl = m.baseUrl
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun refreshCatalogFromNetwork(onDone: (String?) -> Unit) {
        Thread {
            try {
                val text = ProvinceDownloader.fetchText(ProvinceCatalog.MANIFEST_URL)
                val m = ProvinceCatalog.parseManifest(text)
                val errs = ProvinceCatalog.validate(m.provinces)
                if (errs.isNotEmpty()) throw java.io.IOException(errs.first())
                provinceStore.saveCatalogCache(text)
                runOnUiThread {
                    catalog = m.provinces
                    if (m.baseUrl.isNotBlank()) manifestBaseUrl = m.baseUrl
                    provincePanel?.renderAll()
                    onDone(null)
                }
            } catch (e: Throwable) {
                val msg = when (e) {
                    is java.net.UnknownHostException, is java.net.ConnectException -> "اتصال اینترنت برقرار نیست"
                    is java.net.SocketTimeoutException -> "زمان اتصال به گیت‌هاب تمام شد"
                    else -> "دریافت فهرست از گیت‌هاب ناموفق بود"
                }
                runOnUiThread { onDone(msg) }
            }
        }.start()
    }

    private fun applyInitialPosition() {
        val lastId = prefs.getString("last_province", null)
        val installed = catalog.filter { provinceStore.isInstalled(it.id) }
        val target = installed.firstOrNull { it.id == lastId } ?: installed.firstOrNull()
        val startLat: Double
        val startLon: Double
        if (target != null) {
            activeMapId = target.id
            startLat = target.bbox.centerLat
            startLon = target.bbox.centerLon
        } else {
            activeMapId = SAMPLE_ID
            startLat = 35.7430
            startLon = 51.3866
        }
        if (!hasGpsFix) {
            posLat = startLat; posLon = startLon
        }
        loadMapById(activeMapId!!)
    }

    private fun loadMapById(id: String) {
        Thread {
            try {
                val map: IrnavMap = if (id == SAMPLE_ID) {
                    sampleMap ?: IrnavCodec.read(assets.open("sample-tehran.irnav")).also { sampleMap = it }
                } else {
                    IrnavCodec.readFile(provinceStore.mapFile(id))
                }
                runOnUiThread {
                    currentMap = map
                    activeMapId = id
                    mapView?.setMap(map)
                    mapView?.updatePosition(posLat, posLon, headingDeg, speedSmooth)
                    refreshContextInfo()
                    refreshWarnings()
                }
            } catch (_: Throwable) {
                runOnUiThread {
                    if (id != SAMPLE_ID) {
                        activeMapId = null
                        currentMap = null
                        loadMapById(SAMPLE_ID)
                    }
                }
            }
        }.start()
    }

    private fun ensureMapForPosition() {
        if (demoMode) return
        val info = ProvinceCatalog.findByLocation(catalog, posLat, posLon)
        if (info != null && provinceStore.isInstalled(info.id)) {
            if (activeMapId != info.id) {
                prefs.edit().putString("last_province", info.id).apply()
                loadMapById(info.id)
            }
        } else if (activeMapId != null && activeMapId != SAMPLE_ID && info?.id != activeMapId) {
            // از محدودهٔ استان نصب‌شده خارج شدیم
            val stillInside = catalog.firstOrNull { it.id == activeMapId }?.bbox?.contains(posLat, posLon) == true
            if (!stillInside) {
                activeMapId = null
                currentMap = null
                mapView?.setMap(null)
                refreshContextInfo()
            }
        }
    }

    // ------------------------------------------------------------ چیدمان
    private fun computeLayoutAndTheme() {
        val dm = resources.displayMetrics
        val wDp = (dm.widthPixels / dm.density).toInt()
        val hDp = (dm.heightPixels / dm.density).toInt()
        val displayMode = LayoutMode.parseMode(prefs.getString("display_mode", "auto"))
        layoutKind = LayoutMode.resolve(displayMode, wDp, hDp)
        spec = LayoutMode.spec(layoutKind)
        val themeMode = ThemeLogic.parseMode(prefs.getString("theme_mode", "auto"))
        val cal = Calendar.getInstance()
        val kind = ThemeLogic.resolve(themeMode, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        palette = ThemeLogic.palette(kind)
    }

    private fun buildUi() {
        closePanel()
        val p = palette
        val car = layoutKind == LayoutKind.CAR
        val rootView = FrameLayout(this)
        rootView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        rootView.setBackgroundColor(p.bgBottom)

        val mv = VectorMapView(this).apply {
            palette = p
            layoutKind = this@MainActivity.layoutKind
            manualPoints = manualStore.all()
            setMap(currentMap)
            updatePosition(posLat, posLon, headingDeg, speedSmooth)
        }
        rootView.addView(mv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        mapView = mv

        val margin = UiKit.dp(this, spec.marginDp.toFloat())
        val chipH = UiKit.dp(this, if (car) 36 else 32)
        val chipPad = UiKit.dp(this, if (car) 16 else 12)

        fun pillRow(height: Int, padH: Int, fill: Int, border: Int, strokeDp: Float = 1f): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = UiKit.circle(this@MainActivity, fill, border, strokeDp)
                setPadding(padH, 0, padH, 0)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, height)
            }
        }

        fun buildGaugeCluster(sizeDp: Int, badgeDp: Int, pillH: Int, pillTextSize: Float): View {
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            val size = UiKit.dp(this, sizeDp.toFloat())
            val badge = UiKit.dp(this, badgeDp.toFloat())
            val cluster = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(size, size)
            }
            val gv = SpeedGaugeView(this).apply {
                palette = p
                speedKmh = speedSmooth
                statusText = ""
            }
            cluster.addView(gv, FrameLayout.LayoutParams(size, size, Gravity.BOTTOM or Gravity.RIGHT))
            val badgeView = FrameLayout(this).apply {
                background = UiKit.circle(this@MainActivity, p.cameraRed, 0xFFF7F3EC.toInt(), 3f)
                layoutParams = FrameLayout.LayoutParams(badge, badge, Gravity.TOP or Gravity.LEFT)
            }
            val bText = UiKit.text(this, PersianFormat.digits(currentLimit), badgeDp * 0.42f, 0xFFFFFFFF.toInt(), true, Gravity.CENTER)
            bText.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            badgeView.addView(bText)
            cluster.addView(badgeView)
            limitBadgeText = bText
            col.addView(cluster)

            val satRow = pillRow(pillH, UiKit.dp(this, 10f), p.cardFill, p.cardBorder)
            satRow.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, pillH).apply {
                topMargin = UiKit.dp(this@MainActivity, 3f)
            }
            satRow.addView(IconView(this).apply {
                iconName = "sat"; iconColor = p.accent; strokeDp = 1.9f
                layoutParams = LinearLayout.LayoutParams(UiKit.dp(this@MainActivity, 13f), UiKit.dp(this@MainActivity, 13f)).apply {
                    marginEnd = UiKit.dp(this@MainActivity, 5f)
                }
            })
            val sText = UiKit.text(this, satPillLabel(), pillTextSize, p.accent, true)
            satRow.addView(sText)
            satPillText = sText
            col.addView(satRow)
            gaugeView = gv
            return col
        }

        fun buildQuickPill(heightDp: Int, textSize: Float, padH: Int): LinearLayout {
            val h = UiKit.dp(this, heightDp.toFloat())
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(p.quickLight, p.quickDark)).apply {
                    cornerRadius = h / 2f
                    setStroke(Math.max(1, UiKit.dp(this@MainActivity, 1f)), withAlpha(p.quickLight, 150))
                }
                isClickable = true
                setOnClickListener { showQuickRecordDialog() }
                setPadding(UiKit.dp(this@MainActivity, padH.toFloat()), 0, UiKit.dp(this@MainActivity, padH.toFloat()), 0)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, h)
            }.also { btn ->
                btn.addView(IconView(this).apply {
                    iconName = "warning"; iconColor = p.quickInk; strokeDp = 2.1f
                    layoutParams = LinearLayout.LayoutParams(UiKit.dp(this@MainActivity, 21f), UiKit.dp(this@MainActivity, 21f)).apply {
                        marginEnd = UiKit.dp(this@MainActivity, 8f)
                    }
                })
                btn.addView(UiKit.text(this, "ثبت سریع", textSize, p.quickInk, true))
            }
        }

        fun squareButton(
            icon: String, label: String?, sizeDp: Int, heightDp: Int, accent: Boolean, labelSize: Float, onClick: () -> Unit
        ): FrameLayout {
            val w = UiKit.dp(this, sizeDp.toFloat())
            val h = UiKit.dp(this, heightDp.toFloat())
            val box = FrameLayout(this)
            box.layoutParams = LinearLayout.LayoutParams(w, h).apply {
                bottomMargin = UiKit.dp(this@MainActivity, if (car) 10f else 8f)
            }
            box.background = UiKit.rounded(
                this@MainActivity, p.buttonFill,
                if (accent) p.accent else p.buttonBorder,
                if (accent) 1.5f else 1f, if (car) 17f else 15f
            )
            box.isClickable = true
            box.setOnClickListener { onClick() }
            val color = if (accent) p.accent else p.textPrimary
            if (label == null) {
                box.addView(IconView(this).apply {
                    iconName = icon; iconColor = color; strokeDp = 1.9f
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                    val pad = UiKit.dp(this@MainActivity, if (car) 15f else 12f)
                    setMargins(pad, pad, pad, pad)
                })
            } else {
                val col = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                }
                col.addView(IconView(this).apply {
                    iconName = icon; iconColor = color; strokeDp = 1.8f
                    layoutParams = LinearLayout.LayoutParams(UiKit.dp(this@MainActivity, 19f), UiKit.dp(this@MainActivity, 19f))
                })
                val tv = UiKit.text(this, label, labelSize, p.textPrimary, true, Gravity.CENTER).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = UiKit.dp(this@MainActivity, 2f)
                    }
                }
                col.addView(tv)
                box.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER))
                if (label.startsWith("۲")) pitchButtonLabel = tv
            }
            return box
        }

        // ---------------------------------------------------- بالا-چپ: ساعت + GPS
        val topLeft = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        val clockPill = pillRow(chipH, chipPad, p.cardFill, p.cardBorder)
        val cText = UiKit.text(this, currentClock(), if (car) 14.5f else 13f, p.textPrimary, true)
        clockPill.addView(cText)
        clockPillText = cText
        if (car) topLeft.addView(clockPill)
        val gpsPill = pillRow(chipH, chipPad, p.cardFill, p.cardBorder)
        gpsPill.addView(IconView(this).apply {
            iconName = "sat"; iconColor = p.accent; strokeDp = 1.9f
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(this@MainActivity, if (car) 16f else 15f), UiKit.dp(this@MainActivity, if (car) 16f else 15f)).apply {
                marginEnd = UiKit.dp(this@MainActivity, 6f)
            }
        })
        val gText = UiKit.text(this, "GPS", if (car) 14.5f else 13f, p.accent, true)
        gpsPill.addView(gText)
        gpsPillText = gText
        if (car) (gpsPill.layoutParams as LinearLayout.LayoutParams).marginStart = UiKit.dp(this, 8f)
        topLeft.addView(gpsPill)
        rootView.addView(topLeft, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.LEFT).apply {
            topMargin = margin
            marginStart = margin
        })

        // ---------------------------------------------------- بالا-راست: نام خیابان (گوشی) + هشدارها
        val warnBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.RIGHT
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        warningBox = warnBox

        if (car) {
            rootView.addView(warnBox, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.RIGHT).apply {
                topMargin = margin
                marginEnd = margin
            })
        } else {
            val topRight = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.RIGHT
                layoutDirection = View.LAYOUT_DIRECTION_RTL
            }
            val streetPill = pillRow(UiKit.dp(this, 40f), UiKit.dp(this, 18f), p.cardFill, p.accent, 1.2f)
            streetPill.layoutParams = LinearLayout.LayoutParams(UiKit.dp(this, 196f), UiKit.dp(this, 40f))
            val st = UiKit.text(this, currentStreet, 15.5f, p.textPrimary, true, Gravity.CENTER)
            st.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            streetPill.addView(st)
            streetPillText = st
            topRight.addView(streetPill)
            topRight.addView(warnBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(this@MainActivity, 8f)
            })
            rootView.addView(topRight, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.RIGHT).apply {
                topMargin = margin
                marginEnd = margin
            })
        }

        // ---------------------------------------------------- ستون‌های کنترلی
        val btnSize = spec.controlButtonDp
        val btnH = (spec.controlButtonDp * 1.02f).toInt()
        val tallH = btnH + 12
        val labelSize = if (car) 9.5f else 8.5f

        fun togglePitch() {
            val on = !(mapView?.pitch25 ?: true)
            mapView?.pitch25 = on
            pitchButtonLabel?.text = if (on) "۲٫۵ بعدی" else "۲ بعدی"
        }
        fun locateClick() {
            if (hasGpsFix) {
                mapView?.updatePosition(posLat, posLon, headingDeg, speedSmooth)
                refreshWarnings()
                Toast.makeText(this, "روی موقعیت فعلی", Toast.LENGTH_SHORT).show()
            } else {
                startLocation()
                Toast.makeText(this, "در جستجوی موقعیت GPS…", Toast.LENGTH_SHORT).show()
            }
        }

        if (car) {
            val leftCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            leftCol.addView(squareButton("plus", null, btnSize, btnH, false, labelSize) { mapView?.let { it.zoom = it.zoom * 1.25 } })
            leftCol.addView(squareButton("minus", null, btnSize, btnH, false, labelSize) { mapView?.let { it.zoom = it.zoom / 1.25 } })
            leftCol.addView(squareButton("locate", null, btnSize, btnH, true, labelSize) { locateClick() })
            leftCol.addView(squareButton("cube", "۲٫۵ بعدی", btnSize, tallH, false, labelSize) { togglePitch() })
            leftCol.addView(squareButton("layers", null, btnSize, btnH, false, labelSize) { showProvincePanel() })
            leftCol.addView(squareButton("settings", null, btnSize, btnH, false, labelSize) { showSettingsPanel() })
            rootView.addView(leftCol, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.LEFT).apply {
                topMargin = margin + chipH + UiKit.dp(this@MainActivity, 18f)
                marginStart = margin
            })
        } else {
            val sheetH = spec.gaugeSizeDp + 56
            val aboveSheet = UiKit.dp(this, sheetH + 12f)
            val leftCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            leftCol.addView(squareButton("layers", null, btnSize, btnH, false, labelSize) { showProvincePanel() })
            leftCol.addView(squareButton("locate", null, btnSize, btnH, true, labelSize) { locateClick() })
            leftCol.addView(squareButton("settings", null, btnSize, btnH, false, labelSize) { showSettingsPanel() })
            rootView.addView(leftCol, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.LEFT).apply {
                bottomMargin = aboveSheet
                marginStart = margin
            })
            val rightCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            rightCol.addView(squareButton("plus", null, btnSize, btnH, false, labelSize) { mapView?.let { it.zoom = it.zoom * 1.25 } })
            rightCol.addView(squareButton("minus", null, btnSize, btnH, false, labelSize) { mapView?.let { it.zoom = it.zoom / 1.25 } })
            rightCol.addView(squareButton("cube", "۲٫۵ بعدی", btnSize, tallH, false, labelSize) { togglePitch() })
            rootView.addView(rightCol, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.RIGHT).apply {
                bottomMargin = aboveSheet
                marginEnd = margin
            })
        }

        // ---------------------------------------------------- پایین صفحه
        if (car) {
            val quick = buildQuickPill(54, 17f, 22)
            rootView.addView(quick, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 54f), Gravity.BOTTOM or Gravity.LEFT).apply {
                bottomMargin = margin
                marginStart = margin
            })

            // نام خیابان فعلی
            val streetPill = pillRow(UiKit.dp(this, 46f), UiKit.dp(this, 24f), p.cardFill, p.cardBorder)
            streetPill.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 46f), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = margin
            }
            streetPill.minimumWidth = UiKit.dp(this, 190f)
            val st = UiKit.text(this, currentStreet, 16.5f, p.textPrimary, true, Gravity.CENTER)
            st.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            streetPill.addView(st)
            streetPillText = st
            rootView.addView(streetPill)

            // سرعت‌سنج + نشان محدودیت + قرص ماهواره
            val cluster = buildGaugeCluster(spec.gaugeSizeDp, 46, 28, 11.5f)
            rootView.addView(cluster, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.RIGHT).apply {
                bottomMargin = UiKit.dp(this@MainActivity, 10f)
                marginEnd = margin
            })
        } else {
            val sheetH = spec.gaugeSizeDp + 56
            val sheet = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(p.panelSolid)
                    val r = UiKit.dp(this@MainActivity, 26f).toFloat()
                    cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                    setStroke(Math.max(1, UiKit.dp(this@MainActivity, 1f)), p.cardBorder)
                }
            }
            val cluster = buildGaugeCluster(spec.gaugeSizeDp, 38, 24, 10f)
            sheet.addView(cluster, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.LEFT).apply {
                bottomMargin = UiKit.dp(this@MainActivity, 6f)
                marginStart = UiKit.dp(this@MainActivity, 10f)
            })
            val quick = buildQuickPill(60, 18f, 24)
            sheet.addView(quick, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 60f), Gravity.CENTER_VERTICAL or Gravity.RIGHT).apply {
                marginEnd = UiKit.dp(this@MainActivity, 14f)
            })
            rootView.addView(sheet, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, sheetH.toFloat()), Gravity.BOTTOM))
        }

        val attr = UiKit.text(this, attributionLabel(), if (car) 8.5f else 8f, p.textTertiary, false, Gravity.CENTER)
        rootView.addView(attr, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = UiKit.dp(this@MainActivity, 2f)
        })
        attributionText = attr

        setContentView(rootView)
        root = rootView
        updateStatusUi()
        refreshContextInfo()
        refreshWarnings()
    }

    private fun satPillLabel(): String = when {
        demoMode -> "حالت نمایشی"
        hasGpsFix -> if (satCount > 0) "قفل ماهواره | ${PersianFormat.digits(satCount)}" else "قفل ماهواره"
        hasLocationPermission() -> "در جستجوی ماهواره"
        else -> "بدون مجوز مکان"
    }

    private fun provinceLabel(): String = currentMap?.name ?: "نقشه‌ای نصب نیست"

    private fun attributionLabel(): String = "داده‌های نقشه © اوپن‌استریت‌مپ"

    private fun currentClock(): String {
        val cal = Calendar.getInstance()
        return PersianFormat.clock(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }

    private fun refreshContextInfo() {
        val map = currentMap
        if (map == null) {
            currentStreet = "خیابانی انتخاب نشده"
        } else {
            currentStreet = MapQuery.nearestRoadName(map, posLat, posLon, 60.0) ?: "خیابان بی‌نام"
        }
        currentLimit = MapQuery.nearestSpeedLimit(map, posLat, posLon)
        streetPillText?.text = currentStreet
        limitBadgeText?.text = PersianFormat.digits(currentLimit)
    }

    private fun updateStatusUi() {
        val p = palette
        clockPillText?.text = currentClock()
        clockPillText?.setTextColor(p.textPrimary)
        gpsPillText?.text = "GPS"
        gpsPillText?.setTextColor(if (hasGpsFix || demoMode) p.accent else p.textSecondary)
        satPillText?.text = satPillLabel()
        attributionText?.text = attributionLabel()
        refreshContextInfo()
    }

    private fun updateClockAndTheme() {
        val themeMode = ThemeLogic.parseMode(prefs.getString("theme_mode", "auto"))
        val cal = Calendar.getInstance()
        val newKind = ThemeLogic.resolve(themeMode, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        if (newKind != palette.kind) {
            computeLayoutAndTheme()
            buildUi()
        } else {
            clockPillText?.text = currentClock()
            if (hasGpsFix) satPillText?.text = satPillLabel()
        }
    }

    // ------------------------------------------------------------ هشدارها
    private fun refreshWarnings() {
        val map = currentMap
        val hazards: List<Hazard> = map?.hazards ?: emptyList()
        val cameras: List<Camera> = map?.cameras ?: emptyList()
        val manual = manualStore.all()
        val warnings: List<HazardWarning> = HazardAlert.evaluate(
            posLat, posLon,
            if (hasGpsFix) headingDeg else null,
            if (hasGpsFix) speedSmooth else 0.0,
            hazards, cameras, manual
        )
        mapView?.manualPoints = manual
        mapView?.nearestWarning = warnings.firstOrNull()
        val p = palette
        val box = warningBox ?: return
        box.removeAllViews()
        val car = layoutKind == LayoutKind.CAR
        for (w in warnings.take(2)) {
            val camera = HazardAlert.isCamera(w)
            val color = if (camera) p.cameraRed else p.hazardAmber
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = UiKit.circle(this@MainActivity, p.cardFill, withAlpha(color, 120), 1.2f)
                setPadding(UiKit.dp(this@MainActivity, 14f), 0, UiKit.dp(this@MainActivity, 14f), 0)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this@MainActivity, if (car) 36f else 32f)).apply {
                    bottomMargin = UiKit.dp(this@MainActivity, 7f)
                }
            }
            pill.addView(IconView(this).apply {
                iconName = if (camera) "camera" else "bump"
                iconColor = color
                strokeDp = 1.9f
                layoutParams = LinearLayout.LayoutParams(UiKit.dp(this@MainActivity, if (car) 16f else 14f), UiKit.dp(this@MainActivity, if (car) 16f else 14f)).apply {
                    marginEnd = UiKit.dp(this@MainActivity, 6f)
                }
            })
            pill.addView(UiKit.text(this, HazardAlert.pillText(w), if (car) 13.5f else 12f, color, true))
            box.addView(pill)
        }
    }

    // ------------------------------------------------------------ دانلود و حذف استان
    fun startProvinceDownload(p: ProvinceInfo) {
        if (downloading.containsKey(p.id)) return
        val url = ProvinceCatalog.downloadUrl(p, manifestBaseUrl)
        if (url.isBlank()) {
            Toast.makeText(this, "نشانی دانلود این استان در فهرست نیست", Toast.LENGTH_SHORT).show()
            return
        }
        provinceStore.deleteTemp(p.id)
        val st = DownloadState()
        downloading[p.id] = st
        provincePanel?.renderAll()
        Thread {
            try {
                ProvinceDownloader.downloadToFile(
                    url, provinceStore.tempFile(p.id), p.sizeBytes,
                    onProgress = { done, total ->
                        st.done = done
                        if (total > 0) st.total = total
                        runOnUiThread { provincePanel?.onProgress(p.id) }
                    },
                    isCancelled = { st.cancelled.get() }
                )
                val res = provinceStore.installVerified(p.id, p.sha256, p.sizeBytes)
                runOnUiThread {
                    downloading.remove(p.id)
                    when (res) {
                        is ir.mahdi.irannav.core.InstallResult.Success -> {
                            prefs.edit().putString("last_province", p.id).apply()
                            Toast.makeText(this, "استان ${p.nameFa} نصب شد", Toast.LENGTH_SHORT).show()
                            provincePanel?.renderAll()
                            ensureMapForPosition()
                            if (activeMapId == null && !hasGpsFix) {
                                // اگر هنوز GPS نداریم، همان استان تازه را نشان بده
                                posLat = p.bbox.centerLat; posLon = p.bbox.centerLon
                                loadMapById(p.id)
                            }
                        }
                        is ir.mahdi.irannav.core.InstallResult.BadHash -> {
                            Toast.makeText(this, "اعتبارسنجی SHA-256 ناموفق بود؛ فایل ناقص است", Toast.LENGTH_LONG).show()
                            provincePanel?.renderAll()
                        }
                        is ir.mahdi.irannav.core.InstallResult.BadSize -> {
                            Toast.makeText(this, "حجم فایل دانلودشده با فهرست نمی‌خواند", Toast.LENGTH_LONG).show()
                            provincePanel?.renderAll()
                        }
                        else -> {
                            Toast.makeText(this, "نصب بستهٔ نقشه ناموفق بود", Toast.LENGTH_LONG).show()
                            provincePanel?.renderAll()
                        }
                    }
                }
            } catch (e: ProvinceDownloader.CancelledException) {
                runOnUiThread {
                    downloading.remove(p.id)
                    provinceStore.deleteTemp(p.id)
                    provincePanel?.renderAll()
                    Toast.makeText(this, "دانلود لغو شد", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    downloading.remove(p.id)
                    provinceStore.deleteTemp(p.id)
                    provincePanel?.renderAll()
                    val msg = when (e) {
                        is java.net.UnknownHostException, is java.net.ConnectException -> "اتصال اینترنت برقرار نیست"
                        is java.net.SocketTimeoutException -> "زمان اتصال تمام شد"
                        else -> "دانلود ناموفق بود"
                    }
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    fun cancelProvinceDownload(id: String) {
        downloading[id]?.cancelled?.set(true)
    }

    fun deleteProvince(p: ProvinceInfo) {
        AlertDialog.Builder(this, R.style.IranNavDialog)
            .setTitle("حذف نقشهٔ ${p.nameFa}")
            .setMessage("بستهٔ آفلاین این استان از حافظه پاک شود؟ بعداً می‌توانید دوباره دانلود کنید.")
            .setPositiveButton("حذف") { _, _ ->
                provinceStore.delete(p.id)
                if (activeMapId == p.id) {
                    activeMapId = null
                    currentMap = null
                    mapView?.setMap(null)
                    refreshContextInfo()
                    if (!hasGpsFix) loadMapById(SAMPLE_ID) else ensureMapForPosition()
                }
                provincePanel?.renderAll()
                Toast.makeText(this, "نقشهٔ ${p.nameFa} حذف شد", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("انصراف", null)
            .show()
    }

    // ------------------------------------------------------------ پنل‌ها
    fun showProvincePanel() {
        closePanel()
        val panel = ProvincePanel(this)
        provincePanel = panel
        val v = panel.build()
        activePanel = v
        root?.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    fun showSettingsPanel() {
        closePanel()
        val panel = SettingsPanel(this)
        settingsPanel = panel
        val v = panel.build()
        activePanel = v
        root?.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    fun showQuickRecordDialog() {
        QuickRecordDialog(this).show()
    }

    fun closePanel() {
        val v = activePanel
        if (v != null) {
            try { (v.parent as? ViewGroup)?.removeView(v) } catch (_: Throwable) {}
        }
        activePanel = null
        provincePanel = null
        settingsPanel = null
    }

    fun applyDisplayPref(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
        computeLayoutAndTheme()
        buildUi()
    }

    fun applyDemoMode(enabled: Boolean) {
        demoMode = enabled
        prefs.edit().putBoolean("demo_mode", enabled).apply()
        if (enabled) {
            val map = currentMap
            if (map != null) {
                posLat = (map.minLat + map.maxLat) / 2.0
                posLon = (map.minLon + map.maxLon) / 2.0
            }
            smoother.reset()
            speedSmooth = 0.0
            hasGpsFix = false
            mapView?.updatePosition(posLat, posLon, headingDeg, 0.0)
            gaugeView?.let { it.speedKmh = 0.0; it.statusText = "" }
            updateStatusUi()
            refreshContextInfo()
            refreshWarnings()
        } else {
            startLocation()
            updateStatusUi()
        }
    }

    fun refreshManualPoints() {
        mapView?.manualPoints = manualStore.all()
        refreshWarnings()
    }

    override fun onBackPressed() {
        if (activePanel != null) {
            closePanel()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    // ------------------------------------------------------------ گزارش خطای قبلی
    private fun showCrashDialogIfAny() {
        val report = CrashLogger.takeReportForDialog(this) ?: return
        try {
            AlertDialog.Builder(this, R.style.IranNavDialog)
                .setTitle("گزارش خطای قبلی")
                .setMessage(report)
                .setPositiveButton("پاک کردن گزارش") { _, _ -> CrashLogger.clear(this) }
                .setNegativeButton("بستن", null)
                .show()
        } catch (_: Throwable) {
            CrashLogger.releaseDialogAttempt()
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

    companion object {
        const val REQ_LOCATION = 2701
        const val SAMPLE_ID = "sample-tehran"
    }
}
