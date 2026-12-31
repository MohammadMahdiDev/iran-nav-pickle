package ir.mahdi.irannav.ui

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import ir.mahdi.irannav.core.AreaKind
import ir.mahdi.irannav.core.Camera
import ir.mahdi.irannav.core.Geo
import ir.mahdi.irannav.core.Hazard
import ir.mahdi.irannav.core.HazardKind
import ir.mahdi.irannav.core.HazardWarning
import ir.mahdi.irannav.core.IrnavMap
import ir.mahdi.irannav.core.LayoutKind
import ir.mahdi.irannav.core.ManualPoint
import ir.mahdi.irannav.core.MANUAL_KIND_CAMERA
import ir.mahdi.irannav.core.MapProjection
import ir.mahdi.irannav.core.PersianFormat
import ir.mahdi.irannav.core.Place
import ir.mahdi.irannav.core.Road
import ir.mahdi.irannav.core.RoadClass
import ir.mahdi.irannav.core.ThemePalette
import ir.mahdi.irannav.core.ThemeLogic
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * رندرر برداری ۲٫۵ بعدی واقعی روی Canvas (بدون هیچ وابستگی بیرونی):
 *  - بستهٔ `.irnav` را با دوربین پرسپکتیو (pitch) رسم می‌کند: پارک‌ها/پهنه‌های آبی، خیابان‌ها با عرض واقعی،
 *    نام فارسی خیابان‌ها هم‌راستا با جاده، مکان‌ها، دست‌اندازها و دوربین‌های سرعت.
 *  - خودرو (فلش خوابیده روی سطح خیابان با سایهٔ نرم زیرش) همیشه در مرکز جلو است و نقشه با جهت حرکت می‌چرخد.
 *  - فقط ویژگی‌های داخل شعاع دید را رسم می‌کند تا روی مانیتور ۲ گیگابایتی خودرو روان باشد.
 */
class VectorMapView(ctx: Context) : View(ctx) {

    private var prepared: PreparedMap? = null

    var palette: ThemePalette = ThemeLogic.NIGHT
        set(value) { field = value; invalidate() }
    var layoutKind: LayoutKind = LayoutKind.CAR
        set(value) { field = value; invalidate() }

    var centerLat: Double = 35.7000
    var centerLon: Double = 51.4000
    var headingDeg: Double = 0.0
    var speedKmh: Double = 0.0
    var zoom: Double = 1.0
        set(value) { field = value.coerceIn(0.62, 2.4); invalidate() }
    var pitch25: Boolean = true
        set(value) { field = value; invalidate() }

    var manualPoints: List<ManualPoint> = emptyList()
        set(value) { field = value; invalidate() }

    var nearestWarning: HazardWarning? = null
        set(value) { field = value; invalidate() }

    private val density = ctx.resources.displayMetrics.density
    private val typeRegular: Typeface = UiKit.typeface(ctx, false)
    private val typeBold: Typeface = UiKit.typeface(ctx, true)

    private val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val areaStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f * density }
    private val textFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val textHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val iconBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val iconRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    private val areaRoundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private var gradTop = 0
    private var gradBottom = 0
    private var gradShader: LinearGradient? = null
    private var skyShader: LinearGradient? = null

    fun setMap(map: IrnavMap?) {
        prepared = map?.let { PreparedMap(it) }
        invalidate()
    }

    fun currentMapName(): String = prepared?.map?.name ?: ""

    fun updatePosition(lat: Double, lon: Double, heading: Double?, speed: Double) {
        if (lat.isFinite() && lon.isFinite()) {
            centerLat = lat
            centerLon = lon
        }
        if (heading != null && heading.isFinite()) headingDeg = heading
        speedKmh = if (speed.isFinite() && speed > 0) speed else 0.0
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        gradShader = null
        skyShader = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 1f || h <= 1f) return
        val p = palette
        val isCar = layoutKind == LayoutKind.CAR

        // پس‌زمینه: زمین (گرادیان) + آسمان/افق
        if (gradShader == null || gradTop != p.groundTop || gradBottom != p.groundBottom) {
            gradShader = LinearGradient(0f, 0f, 0f, h, p.groundTop, p.groundBottom, Shader.TileMode.CLAMP)
            skyShader = LinearGradient(0f, 0f, 0f, max(1f, h * 0.45f), p.bgTop, p.bgBottom, Shader.TileMode.CLAMP)
            gradTop = p.groundTop
            gradBottom = p.groundBottom
        }
        roadPaint.shader = gradShader
        canvas.drawRect(0f, 0f, w, h, roadPaint)
        roadPaint.shader = null

        val kv = (4.8f * (w / 1024f) * zoom * (if (isCar) 1.0f else 1.12f)).toDouble()
        val phiDeg = if (pitch25) (if (isCar) 42.0 else 36.0) else 78.0
        val vehSy = if (isCar) h * 0.575f else h * 0.62f
        val yc0 = if (isCar) h * 0.4167f else h * 0.40f
        val proj = MapProjection(w, h, phiDeg, kv, 30.0, vehSy, yc0)

        // آسمان بالای افق
        val hy = proj.horizonY.coerceIn(-1f, h)
        if (hy > 0f) {
            roadPaint.shader = skyShader
            canvas.drawRect(0f, 0f, w, hy + 2f, roadPaint)
            roadPaint.shader = null
            // هالهٔ گرم افق
            val haze = Paint(Paint.ANTI_ALIAS_FLAG)
            haze.shader = RadialGradient(
                w / 2f, hy, w * 0.7f,
                intArrayOf(withAlpha(p.accent, 26), withAlpha(p.accent, 0)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, max(0f, hy - h * 0.18f), w, min(h, hy + h * 0.22f), haze)
        }

        val pm = prepared
        if (pm == null) {
            drawEmptyHint(canvas, w, h, p)
            drawVehicle(canvas, w, h, vehSy, p)
            return
        }

        val cullR = 780.0 / zoom
        val originLat = centerLat
        val originLon = centerLon
        val hdg = headingDeg

        // --- ۱) پارک‌ها و آب
        for (a in pm.areas) {
            if (!bboxNear(a.minLat, a.minLon, a.maxLat, a.maxLon, originLat, originLon, cullR + 120.0)) continue
            drawArea(canvas, proj, a, originLat, originLon, hdg, p)
        }

        // --- ۲) خیابان‌ها: از فرعی به اصلی (کلاس ۵→۱)
        for (cls in intArrayOf(RoadClass.SERVICE, RoadClass.RESIDENTIAL, RoadClass.SECONDARY, RoadClass.PRIMARY, RoadClass.FREEWAY)) {
            for (r in pm.roadsByClass[cls] ?: emptyList()) {
                if (!bboxNear(r.minLat, r.minLon, r.maxLat, r.maxLon, originLat, originLon, cullR)) continue
                val fill: Int
                val casing: Int
                val widthM: Double
                val casingM: Double
                when (cls) {
                    RoadClass.FREEWAY -> { fill = p.roadFreewayFill; casing = p.roadFreewayCasing; widthM = 10.5; casingM = 2.4 }
                    RoadClass.PRIMARY -> { fill = p.roadPrimaryFill; casing = p.roadPrimaryCasing; widthM = 8.8; casingM = 2.0 }
                    RoadClass.SECONDARY -> { fill = p.roadSecondaryFill; casing = p.roadSecondaryCasing; widthM = 6.4; casingM = 1.6 }
                    RoadClass.RESIDENTIAL -> { fill = p.roadLocalFill; casing = p.roadLocalCasing; widthM = 4.4; casingM = 1.3 }
                    else -> { fill = p.roadLocalFill; casing = p.roadLocalCasing; widthM = 3.0; casingM = 1.0 }
                }
                drawRoad(canvas, proj, r, originLat, originLon, hdg, fill, casing, widthM, casingM, p.roadCenterLine)
            }
        }

        // --- ۳) نام خیابان‌ها (هم‌راستا با جاده)
        drawRoadLabels(canvas, proj, pm, originLat, originLon, hdg, kv, p, w, h)

        // --- ۴) نام شهرها/روستاها
        drawPlaces(canvas, proj, pm.places, originLat, originLon, hdg, kv, p, w, h, cullR)

        // --- ۵) دست‌اندازها، دوربین‌ها و نقاط ثبت دستی
        drawSafetyLayers(canvas, proj, pm, originLat, originLon, hdg, kv, p, w, h, cullR)

        // --- ۶) خودرو
        drawVehicle(canvas, w, h, vehSy, p)
    }

    private fun drawEmptyHint(canvas: Canvas, w: Float, h: Float, p: ThemePalette) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.textSecondary
            textAlign = Paint.Align.CENTER
            typeface = typeBold
            textSize = UiKit.sp(context, 15f)
        }
        canvas.drawText("نقشه‌ای برای این منطقه نصب نیست", w / 2f, h * 0.42f, paint)
        paint.typeface = typeRegular
        paint.textSize = UiKit.sp(context, 12.5f)
        canvas.drawText("از «نقشه‌های آفلاین» استان را دانلود کنید", w / 2f, h * 0.42f + UiKit.dp(context, 24f).toFloat(), paint)
    }

    private fun drawArea(canvas: Canvas, proj: MapProjection, a: PreparedArea, originLat: Double, originLon: Double, heading: Double, p: ThemePalette) {
        val pts = a.area.pts
        if (pts.size < 3) return
        val path = Path()
        var started = false
        var count = 0
        for (pt in pts) {
            val (east, north) = Geo.toLocalMeters(originLat, originLon, pt.lat, pt.lon)
            val (rx, fy) = Geo.rotateToHeading(east, north, heading)
            val sp = proj.project(rx, fy) ?: continue
            if (!started) { path.moveTo(sp.x, sp.y); started = true } else path.lineTo(sp.x, sp.y)
            count++
        }
        if (count < 3) return
        path.close()
        val fillColor = if (a.area.kind == AreaKind.WATER) p.waterFill else p.parkFill
        areaPaint.color = fillColor
        canvas.drawPath(path, areaPaint)
        // گوشه‌های نرم با خط‌کشی هم‌رنگ
        areaRoundPaint.color = fillColor
        areaRoundPaint.strokeWidth = 9f * density
        canvas.drawPath(path, areaRoundPaint)
        areaStroke.color = if (a.area.kind == AreaKind.WATER) withAlpha(fillColor, 200) else p.parkStroke
        canvas.drawPath(path, areaStroke)
    }

    private fun drawRoad(
        canvas: Canvas, proj: MapProjection, r: PreparedRoad,
        originLat: Double, originLon: Double, heading: Double,
        fill: Int, casing: Int, widthM: Double, casingM: Double, centerLine: Int
    ) {
        val pts = r.road.pts
        val n = pts.size
        if (n < 2) return
        val wx = DoubleArray(n)
        val wy = DoubleArray(n)
        for (i in 0 until n) {
            val (east, north) = Geo.toLocalMeters(originLat, originLon, pts[i].lat, pts[i].lon)
            val (rx, fy) = Geo.rotateToHeading(east, north, heading)
            wx[i] = rx; wy[i] = fy
        }
        val fillPath = Path()
        val casingPath = Path()
        val centerPath = Path()
        var any = false
        var centerStarted = false
        var lastCenterIdx = -2
        val minHalfPx = 0.55f * density
        for (i in 0 until n - 1) {
            val y0 = wy[i]; val y1 = wy[i + 1]
            if (y0 < -28.0 && y1 < -28.0) continue
            if (y0 > 1300.0 && y1 > 1300.0) continue
            val tx0 = wx[min(n - 1, i + 1)] - wx[max(0, i - 1)]
            val ty0 = wy[min(n - 1, i + 1)] - wy[max(0, i - 1)]
            val tx1 = wx[i + 1] - wx[i]
            val ty1 = wy[i + 1] - wy[i]
            val l0 = hypot(tx0, ty0).let { if (it < 1e-9) 1.0 else it }
            val l1 = hypot(tx1, ty1).let { if (it < 1e-9) 1.0 else it }
            val n0x = -ty0 / l0; val n0y = tx0 / l0
            val n1x = -ty1 / l1; val n1y = tx1 / l1
            val sp0 = proj.project(wx[i], wy[i]) ?: continue
            val sp1 = proj.project(wx[i + 1], wy[i + 1]) ?: continue
            if (!centerStarted || lastCenterIdx != i) {
                centerPath.moveTo(sp0.x, sp0.y)
                centerStarted = true
            }
            centerPath.lineTo(sp1.x, sp1.y)
            lastCenterIdx = i + 1
            if (sp0.x < -260f && sp1.x < -260f) continue
            if (sp0.x > this.width + 260f && sp1.x > this.width + 260f) continue
            if (sp0.y > this.height + 200f && sp1.y > this.height + 200f) continue
            val hw0 = max(widthM / 2.0, (minHalfPx / max(sp0.scale, 0.02f)).toDouble())
            val hw1 = max(widthM / 2.0, (minHalfPx / max(sp1.scale, 0.02f)).toDouble())
            val cw0 = hw0 + casingM
            val cw1 = hw1 + casingM
            // چهار گوشهٔ نوار در دنیا
            val p0 = proj.project(wx[i] + n0x * hw0, wy[i] + n0y * hw0)
            val p1 = proj.project(wx[i] - n0x * hw0, wy[i] - n0y * hw0)
            val p2 = proj.project(wx[i + 1] - n1x * hw1, wy[i + 1] - n1y * hw1)
            val p3 = proj.project(wx[i + 1] + n1x * hw1, wy[i + 1] + n1y * hw1)
            if (p0 != null && p1 != null && p2 != null && p3 != null) {
                quad(fillPath, p0.x, p0.y, p1.x, p1.y, p2.x, p2.y, p3.x, p3.y)
                any = true
            }
            val c0 = proj.project(wx[i] + n0x * cw0, wy[i] + n0y * cw0)
            val c1 = proj.project(wx[i] - n0x * cw0, wy[i] - n0y * cw0)
            val c2 = proj.project(wx[i + 1] - n1x * cw1, wy[i + 1] - n1y * cw1)
            val c3 = proj.project(wx[i + 1] + n1x * cw1, wy[i + 1] + n1y * cw1)
            if (c0 != null && c1 != null && c2 != null && c3 != null) {
                quad(casingPath, c0.x, c0.y, c1.x, c1.y, c2.x, c2.y, c3.x, c3.y)
            }
        }
        if (!any) return
        roadPaint.color = casing
        if (casingPath.isEmpty) canvas.drawPath(fillPath, roadPaint) else {
            canvas.drawPath(casingPath, roadPaint)
            roadPaint.color = fill
            canvas.drawPath(fillPath, roadPaint)
        }
        // خط‌چین وسط خیابان (طراحی هارک)
        centerPaint.color = centerLine
        centerPaint.alpha = 210
        centerPaint.strokeWidth = Math.max(1.0f, 1.25f * density)
        centerPaint.pathEffect = DashPathEffect(floatArrayOf(6.5f * density, 6.0f * density), 0f)
        canvas.drawPath(centerPath, centerPaint)
    }

    private fun quad(path: Path, x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        path.moveTo(x0, y0); path.lineTo(x1, y1); path.lineTo(x2, y2); path.lineTo(x3, y3); path.close()
    }

    private fun drawRoadLabels(
        canvas: Canvas, proj: MapProjection, pm: PreparedMap,
        originLat: Double, originLon: Double, heading: Double,
        kv: Double, p: ThemePalette, w: Float, h: Float
    ) {
        val occupied = HashSet<Long>()
        val seenNames = HashMap<String, Int>()
        for (lb in pm.labels) {
            if (lb.cls == RoadClass.SERVICE) continue
            if (lb.cls == RoadClass.RESIDENTIAL && zoom < 1.15) continue
            val used = seenNames[lb.name] ?: 0
            if (used >= 2) continue
            val (east, north) = Geo.toLocalMeters(originLat, originLon, lb.lat, lb.lon)
            val (rx, fy) = Geo.rotateToHeading(east, north, heading)
            val sp = proj.project(rx, fy) ?: continue
            if (sp.x < -40f || sp.x > w + 40f) continue
            if (sp.y < h * 0.055f || sp.y > h * 0.94f) continue
            // سلول مکانی برای جلوگیری از روی‌هم‌افتادگی برچسب‌ها
            val cell = 104.0 * density
            val key = (Math.floor(sp.x / cell).toLong() shl 32) xor Math.floor(sp.y / (cell * 0.62)).toLong()
            if (key in occupied) continue

            val baseSp = when (lb.cls) {
                RoadClass.FREEWAY -> 18f
                RoadClass.PRIMARY -> 15.5f
                RoadClass.SECONDARY -> 13f
                else -> 12f
            }
            val sc = ((sp.scale / kv).coerceIn(0.55, 2.2)).let { Math.pow(it, 0.32).toFloat() }.coerceIn(0.82f, 1.16f)
            val textPx = UiKit.sp(context, baseSp * sc)
            val color = when (lb.cls) {
                RoadClass.FREEWAY -> p.labelPrimary
                RoadClass.PRIMARY -> p.labelPrimary
                RoadClass.SECONDARY -> p.labelSecondary
                else -> p.labelMinor
            }
            // زاویهٔ برچسب هم‌راستا با جهت خیابان
            val (ex2, no2) = Geo.toLocalMeters(originLat, originLon, lb.lat, lb.lon)
            val (rx2, fy2) = Geo.rotateToHeading(ex2, no2, heading)
            val dirRight = sin(Math.toRadians(lb.bearing - heading))
            val dirForward = cos(Math.toRadians(lb.bearing - heading))
            val sp2 = proj.project(rx2 + dirRight * 12.0, fy2 + dirForward * 12.0)
            var angle = 0f
            if (sp2 != null) {
                angle = Math.toDegrees(atan2((sp2.y - sp.y).toDouble(), (sp2.x - sp.x).toDouble())).toFloat()
                if (angle > 90f || angle < -90f) angle += if (angle < 0f) 180f else -180f
            }
            val bold = lb.cls == RoadClass.FREEWAY || lb.cls == RoadClass.PRIMARY
            val paint = textFill
            paint.typeface = if (bold) typeBold else typeRegular
            paint.textSize = textPx
            paint.color = color
            val halo = textHalo
            halo.typeface = paint.typeface
            halo.textSize = textPx
            halo.color = p.labelHalo
            halo.strokeWidth = (if (bold) 3.6f else 3.0f) * density
            canvas.save()
            canvas.rotate(angle, sp.x, sp.y)
            canvas.drawText(lb.name, sp.x, sp.y + textPx * 0.34f, halo)
            canvas.drawText(lb.name, sp.x, sp.y + textPx * 0.34f, paint)
            canvas.restore()
            occupied.add(key)
            seenNames[lb.name] = used + 1
        }
    }

    private fun drawPlaces(
        canvas: Canvas, proj: MapProjection, places: List<Place>,
        originLat: Double, originLon: Double, heading: Double,
        kv: Double, p: ThemePalette, w: Float, h: Float, cullR: Double
    ) {
        if (places.isEmpty()) return
        val seen = HashSet<String>()
        // شهرها اول
        for (pl in places.sortedBy { it.rank }) {
            if (pl.name.isBlank() || pl.name in seen) continue
            val dist = Geo.distanceMeters(originLat, originLon, pl.lat, pl.lon)
            if (dist > cullR * 1.6) continue
            val (east, north) = Geo.toLocalMeters(originLat, originLon, pl.lat, pl.lon)
            val (rx, fy) = Geo.rotateToHeading(east, north, heading)
            val sp = proj.project(rx, fy) ?: continue
            if (sp.x < 20f || sp.x > w - 20f || sp.y < h * 0.07f || sp.y > h * 0.93f) continue
            seen.add(pl.name)
            val baseSp = when (pl.rank) { 1 -> 15f; 2 -> 13f; else -> 11.5f }
            val textPx = UiKit.sp(context, baseSp)
            textFill.typeface = if (pl.rank <= 1) typeBold else typeRegular
            textFill.textSize = textPx
            textFill.color = p.labelPrimary
            textHalo.typeface = textFill.typeface
            textHalo.textSize = textPx
            textHalo.color = p.labelHalo
            textHalo.strokeWidth = 3.2f * density
            canvas.drawText(pl.name, sp.x, sp.y + textPx * 0.34f, textHalo)
            canvas.drawText(pl.name, sp.x, sp.y + textPx * 0.34f, textFill)
        }
    }

    private fun drawSafetyLayers(
        canvas: Canvas, proj: MapProjection, pm: PreparedMap,
        originLat: Double, originLon: Double, heading: Double,
        kv: Double, p: ThemePalette, w: Float, h: Float, cullR: Double
    ) {
        val baseSize = UiKit.dp(context, 15f).toFloat() * 2f // ~۳۰dp نیم‌عرض نشان
        fun drawBadge(
            lat: Double, lon: Double, icon: String, fill: Int, iconColor: Int,
            isWarn: Boolean, manual: Boolean, limit: Int
        ) {
            val dist = Geo.distanceMeters(originLat, originLon, lat, lon)
            if (dist > min(cullR, 820.0)) return
            val (east, north) = Geo.toLocalMeters(originLat, originLon, lat, lon)
            val (rx, fy) = Geo.rotateToHeading(east, north, heading)
            val sp = proj.project(rx, fy) ?: return
            if (sp.x < -40f || sp.x > w + 40f || sp.y < h * 0.03f || sp.y > h * 0.96f) return
            val sc = ((sp.scale / kv).coerceIn(0.4, 2.0)).let { Math.pow(it, 0.22).toFloat() }.coerceIn(0.74f, 1.12f)
            val r = baseSize * sc
            val corner = 8f * density * sc
            // سایهٔ نرم زیر نشان
            val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x70000000
                maskFilter = BlurMaskFilter(4f * density, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawRoundRect(RectF(sp.x - r, sp.y - r + 2f * density, sp.x + r, sp.y + r + 3f * density), corner, corner, shadow)
            // بدنهٔ مربع گرد
            iconBg.color = fill
            canvas.drawRoundRect(RectF(sp.x - r, sp.y - r, sp.x + r, sp.y + r), corner, corner, iconBg)
            // حاشیهٔ سفید/روشن
            iconRing.color = p.badgeText
            iconRing.strokeWidth = 1.8f * density * sc
            canvas.drawRoundRect(RectF(sp.x - r, sp.y - r, sp.x + r, sp.y + r), corner, corner, iconRing)
            if (isWarn) {
                ringPaint.color = withAlpha(p.accent, 170)
                ringPaint.strokeWidth = 2.4f * density
                val rr = r + 6f * density
                canvas.drawRoundRect(RectF(sp.x - rr, sp.y - rr, sp.x + rr, sp.y + rr), corner + 4f * density, corner + 4f * density, ringPaint)
            }
            if (manual) {
                ringPaint.color = withAlpha(p.accent, 220)
                ringPaint.strokeWidth = 1.6f * density
                val rr = r - 3f * density
                canvas.drawRoundRect(RectF(sp.x - rr, sp.y - rr, sp.x + rr, sp.y + rr), corner, corner, ringPaint)
            }
            IconDrawer.draw(canvas, icon, sp.x, sp.y, r * 1.35f, iconColor, 2.0f)
            if (limit > 0) {
                // میلهٔ زیر نشان + قرص محدودیت سرعت
                val stemTop = sp.y + r
                val stemBottom = sp.y + r + 12f * density * sc
                iconRing.color = withAlpha(p.labelPrimary, 200)
                iconRing.strokeWidth = 1.4f * density
                canvas.drawLine(sp.x, stemTop, sp.x, stemBottom, iconRing)
                val pw = 17f * density * sc
                val ph = 10f * density * sc
                val pillTop = stemBottom
                val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF7F3EC.toInt() }
                canvas.drawRoundRect(RectF(sp.x - pw, pillTop, sp.x + pw, pillTop + ph * 2f), 5f * density * sc, 5f * density * sc, white)
                textFill.typeface = typeBold
                textFill.textSize = 11.5f * density * sc
                textFill.color = 0xFF1B120B.toInt()
                val label = PersianFormat.digits(limit)
                canvas.drawText(label, sp.x, pillTop + ph * 2f * 0.72f, textFill)
            }
        }

        val warn = nearestWarning
        for (hz in pm.hazards) {
            val isWarn = warn != null && warn.source == "hazard" && Math.abs(warn.lat - hz.lat) < 1e-7 && Math.abs(warn.lon - hz.lon) < 1e-7
            drawBadge(hz.lat, hz.lon, "bump", p.hazardAmber, p.accentInk, isWarn, false, 0)
        }
        for (c in pm.cameras) {
            val isWarn = warn != null && warn.source == "camera" && Math.abs(warn.lat - c.lat) < 1e-7 && Math.abs(warn.lon - c.lon) < 1e-7
            drawBadge(c.lat, c.lon, "camera", p.cameraRed, p.badgeText, isWarn, false, c.maxSpeedKmh)
        }
        for (m in manualPoints) {
            val isWarn = warn != null && warn.source == "manual" && Math.abs(warn.lat - m.lat) < 1e-7 && Math.abs(warn.lon - m.lon) < 1e-7
            val camera = m.kind == MANUAL_KIND_CAMERA
            drawBadge(
                m.lat, m.lon,
                if (camera) "camera" else "bump",
                if (camera) p.cameraRed else p.hazardAmber,
                if (camera) p.badgeText else p.accentInk,
                isWarn, true, 0
            )
        }
    }

    /** فلش جهت‌یابی خوابیده‌تر و هم‌راستا با سطح خیابان با سایهٔ نرم زیرش (طراحی هارک) */
    private fun drawVehicle(canvas: Canvas, w: Float, h: Float, vehSy: Float, p: ThemePalette) {
        val cx = w / 2f
        val cy = vehSy
        val d = density
        val aw = 66f * d
        val ah = 54f * d

        // هالهٔ گرم زیر خودرو
        val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        glow.shader = RadialGradient(
            cx, cy + 4f * d, aw * 0.90f,
            intArrayOf(withAlpha(p.accent, 54), withAlpha(p.accent, 0)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawOval(RectF(cx - aw, cy - ah * 0.6f, cx + aw, cy + ah * 0.95f), glow)

        // سایهٔ نرم و پهن خوابیده زیر فلش (چسبیده به سطح جاده)
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99000000.toInt()
            maskFilter = BlurMaskFilter(6f * d, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawOval(RectF(cx - aw * 0.44f, cy + ah * 0.16f, cx + aw * 0.44f, cy + ah * 0.56f), shadow)

        val tipX = cx
        val tipY = cy - ah * 0.64f
        val wingY = cy + ah * 0.40f
        val notchY = cy + ah * 0.04f
        val halfW = aw * 0.50f

        val left = Path().apply {
            moveTo(tipX, tipY); lineTo(cx - halfW, wingY); lineTo(cx, notchY); close()
        }
        val right = Path().apply {
            moveTo(tipX, tipY); lineTo(cx + halfW, wingY); lineTo(cx, notchY); close()
        }
        val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(tipX, tipY, cx - halfW, wingY, p.vehicleDark, p.vehicleLight, Shader.TileMode.CLAMP)
        }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(tipX, tipY, cx + halfW, wingY, 0xFFFFFFFF.toInt(), p.vehicleLight, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(left, leftPaint)
        canvas.drawPath(right, rightPaint)

        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = p.vehicleRim
            strokeWidth = 1.7f * d
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(left, rim)
        canvas.drawPath(right, rim)
        // خط مرکزی
        val center = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.vehicleRim
            strokeWidth = 1.1f * d
            alpha = 190
        }
        val clo = kotlin.math.min(0xFF000000.toInt(), Color.TRANSPARENT)
        canvas.drawLine(tipX, tipY + 2.5f * d, cx, notchY, center)
    }

    private fun bboxNear(
        minLat: Double, minLon: Double, maxLat: Double, maxLon: Double,
        lat: Double, lon: Double, radiusM: Double
    ): Boolean {
        val dLat = when {
            lat < minLat -> minLat - lat
            lat > maxLat -> lat - maxLat
            else -> 0.0
        } * 110540.0
        val dLon = when {
            lon < minLon -> minLon - lon
            lon > maxLon -> lon - maxLon
            else -> 0.0
        } * 111320.0 * cos(Math.toRadians(lat))
        return hypot(dLat, dLon) <= radiusM
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

    // ------------------------------------------------------------ دادهٔ پیش‌پردازش‌شده
    private class PreparedRoad(val road: Road, val minLat: Double, val minLon: Double, val maxLat: Double, val maxLon: Double)
    private class PreparedArea(val area: ir.mahdi.irannav.core.Area, val minLat: Double, val minLon: Double, val maxLat: Double, val maxLon: Double)
    private class RoadLabel(val name: String, val cls: Int, val lat: Double, val lon: Double, val bearing: Double)

    private class PreparedMap(val map: IrnavMap) {
        val roadsByClass: Map<Int, List<PreparedRoad>>
        val areas: List<PreparedArea>
        val labels: List<RoadLabel>
        val places: List<Place> = map.places
        val hazards: List<Hazard> = map.hazards
        val cameras: List<Camera> = map.cameras

        init {
            val byClass = HashMap<Int, MutableList<PreparedRoad>>()
            val labelList = ArrayList<RoadLabel>()
            for (r in map.roads) {
                if (r.pts.isEmpty()) continue
                var minLa = Double.MAX_VALUE; var maxLa = -Double.MAX_VALUE
                var minLo = Double.MAX_VALUE; var maxLo = -Double.MAX_VALUE
                for (pt in r.pts) {
                    if (pt.lat < minLa) minLa = pt.lat
                    if (pt.lat > maxLa) maxLa = pt.lat
                    if (pt.lon < minLo) minLo = pt.lon
                    if (pt.lon > maxLo) maxLo = pt.lon
                }
                byClass.getOrPut(r.cls) { ArrayList() }.add(PreparedRoad(r, minLa, minLo, maxLa, maxLo))
                if (r.name.isNotBlank() && r.pts.size >= 2) {
                    val n = r.pts.size
                    val anchors = if (n >= 6) listOf(n / 3, (n * 2) / 3) else listOf(n / 2)
                    for (idx in anchors) {
                        val i = idx.coerceIn(1, n - 1)
                        val a = r.pts[i - 1]; val b = r.pts[min(n - 1, i + 1)]
                        val brg = Geo.bearingDegrees(a.lat, a.lon, b.lat, b.lon)
                        val p = r.pts[i]
                        labelList.add(RoadLabel(r.name, r.cls, p.lat, p.lon, brg))
                    }
                }
            }
            roadsByClass = byClass
            labels = labelList.sortedBy { it.cls }
            areas = map.areas.filter { it.pts.size >= 3 }.map { a ->
                var minLa = Double.MAX_VALUE; var maxLa = -Double.MAX_VALUE
                var minLo = Double.MAX_VALUE; var maxLo = -Double.MAX_VALUE
                for (pt in a.pts) {
                    if (pt.lat < minLa) minLa = pt.lat
                    if (pt.lat > maxLa) maxLa = pt.lat
                    if (pt.lon < minLo) minLo = pt.lon
                    if (pt.lon > maxLo) maxLo = pt.lon
                }
                PreparedArea(a, minLa, minLo, maxLa, maxLo)
            }
        }
    }
}
