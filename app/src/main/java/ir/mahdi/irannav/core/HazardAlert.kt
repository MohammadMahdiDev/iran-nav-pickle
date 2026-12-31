package ir.mahdi.irannav.core

data class HazardWarning(
    val source: String, // "hazard" | "camera" | "manual"
    val kind: Int,
    val title: String,
    val distanceM: Double,
    val lat: Double,
    val lon: Double,
    val maxSpeedKmh: Int = 0
)

/**
 * هشدار نزدیک‌شدن آفلاین به دست‌اندازها و دوربین‌های سرعت (از بستهٔ استان + نقاط ثبت دستی).
 * منطق خالص و تست‌پذیر: فاصلهٔ هاورساین + فیلتر «جلو بودن» وقتی سرعت و جهت در دست است.
 */
object HazardAlert {
    const val HAZARD_WARN_M = 220.0
    const val CAMERA_WARN_M = 550.0
    const val AHEAD_MAX_ANGLE_DEG = 80.0
    const val MIN_HEADING_SPEED_KMH = 5.0
    const val MAX_WARNINGS = 3

    fun evaluate(
        lat: Double,
        lon: Double,
        headingDeg: Double?,
        speedKmh: Double,
        hazards: List<Hazard>,
        cameras: List<Camera>,
        manualPoints: List<ManualPoint>,
        hazardWarnM: Double = HAZARD_WARN_M,
        cameraWarnM: Double = CAMERA_WARN_M
    ): List<HazardWarning> {
        val useHeading = headingDeg != null && speedKmh >= MIN_HEADING_SPEED_KMH
        val out = ArrayList<HazardWarning>()
        fun consider(
            source: String, kind: Int, title: String, pLat: Double, pLon: Double,
            limitM: Double, maxSpeed: Int
        ) {
            val d = Geo.distanceMeters(lat, lon, pLat, pLon)
            if (d > limitM) return
            if (useHeading) {
                val brg = Geo.bearingDegrees(lat, lon, pLat, pLon)
                if (Geo.angleDifference(brg, headingDeg!!) > AHEAD_MAX_ANGLE_DEG) return
            }
            out.add(HazardWarning(source, kind, title, d, pLat, pLon, maxSpeed))
        }
        for (h in hazards) consider("hazard", h.kind, HazardKind.label(h.kind), h.lat, h.lon, hazardWarnM, 0)
        for (c in cameras) consider("camera", c.kind, CameraKind.label(c.kind), c.lat, c.lon, cameraWarnM, c.maxSpeedKmh)
        for (m in manualPoints) {
            if (m.kind == MANUAL_KIND_CAMERA) {
                consider("manual", CameraKind.FIXED, "دوربین سرعت (ثبت دستی)", m.lat, m.lon, cameraWarnM, 0)
            } else {
                consider("manual", HazardKind.OTHER, "دست‌انداز (ثبت دستی)", m.lat, m.lon, hazardWarnM, 0)
            }
        }
        out.sortBy { it.distanceM }
        return out.take(MAX_WARNINGS)
    }

    /** متن کامل فارسی برای بنر: «سرعت‌گیر در ۴۵ متری» */
    fun text(w: HazardWarning): String {
        val dist = PersianFormat.digits(Math.round(w.distanceM).coerceAtLeast(1)) + " متری"
        return if (w.maxSpeedKmh > 0) "${w.title} در $dist · محدودیت ${PersianFormat.digits(w.maxSpeedKmh)}"
        else "${w.title} در $dist"
    }

    /** متن قرص هشدار طراحی هارک: «دست‌انداز | ۱۸۰ متر» یا «دوربین ۶۰ | ۴۵۰ متر» */
    fun pillText(w: HazardWarning): String {
        val isCamera = w.source == "camera" || w.title.contains("دوربین")
        val label = if (isCamera) {
            if (w.maxSpeedKmh > 0) "دوربین ${PersianFormat.digits(w.maxSpeedKmh)}" else "دوربین"
        } else {
            "دست‌انداز"
        }
        val dist = PersianFormat.digits(Math.round(w.distanceM).coerceAtLeast(1)) + " متر"
        return "$label | $dist"
    }

    fun isCamera(w: HazardWarning): Boolean = w.source == "camera" || w.title.contains("دوربین")
}
