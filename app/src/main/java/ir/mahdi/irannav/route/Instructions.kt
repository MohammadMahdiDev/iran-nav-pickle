package ir.mahdi.irannav.route

import kotlin.math.abs

enum class Maneuver { DEPART, STRAIGHT, SLIGHT_RIGHT, RIGHT, SHARP_RIGHT, SLIGHT_LEFT, LEFT, SHARP_LEFT, UTURN, ROUNDABOUT, ARRIVE }

/**
 * یک دستور پیچ‌به‌پیچ. [atM] فاصله از آغاز مسیر تا نقطهٔ مانور، [lengthM] طول تا مانور بعدی.
 */
data class Step(val maneuver: Maneuver, val name: String, val atM: Double, val lengthM: Double,
                val lat: Double, val lon: Double, val exit: Int = 0) {
    /** متن دستور بدون فاصله، مثل «به راست بپیچید و وارد خیابان آزادی شوید» */
    val text: String get() = Instructions.text(this)
}

object Instructions {

    /** زاویهٔ چرخش (درجه، مثبت = راست) از جهت ورودی به جهت خروجی */
    fun turnAngle(inBearing: Double, outBearing: Double): Double {
        var d = outBearing - inBearing
        while (d > 180) d -= 360
        while (d <= -180) d += 360
        return d
    }

    fun classify(turn: Double): Maneuver {
        val a = abs(turn)
        val right = turn > 0
        return when {
            a < 20 -> Maneuver.STRAIGHT
            a < 45 -> if (right) Maneuver.SLIGHT_RIGHT else Maneuver.SLIGHT_LEFT
            a < 135 -> if (right) Maneuver.RIGHT else Maneuver.LEFT
            a < 165 -> if (right) Maneuver.SHARP_RIGHT else Maneuver.SHARP_LEFT
            else -> Maneuver.UTURN
        }
    }

    /** جهت انتهایی یک چندخطی در حدود ۲۰ متر آخر */
    private fun endBearing(p: DoubleArray): Double {
        val m = p.size / 2
        val la = p[(m - 1) * 2]; val lo = p[(m - 1) * 2 + 1]
        var k = m - 2
        while (k > 0 && Geo2.dist(p[k * 2], p[k * 2 + 1], la, lo) < 20) k--
        return Geo2.bearing(p[k * 2], p[k * 2 + 1], la, lo)
    }

    private fun startBearing(p: DoubleArray): Double {
        val la = p[0]; val lo = p[1]
        var k = 1
        val m = p.size / 2
        while (k < m - 1 && Geo2.dist(la, lo, p[k * 2], p[k * 2 + 1]) < 20) k++
        return Geo2.bearing(la, lo, p[k * 2], p[k * 2 + 1])
    }

    /**
     * دستورها از تکه‌های مسیر. [exitsAt] برای گره‌ای که روی میدان از آن می‌گذریم می‌گوید آیا خروجیِ
     * مجاز دیگری دارد (شمارش خروجی‌های میدان)؛ [nameOf] شمارهٔ نام را به متن تبدیل می‌کند.
     */
    fun build(pieces: List<Piece>, nameOf: (Int) -> String, exitsAt: (Int) -> Boolean): List<Step> {
        val steps = ArrayList<Step>()
        if (pieces.isEmpty()) return steps
        val p0 = pieces[0]
        steps += Step(Maneuver.DEPART, nameOf(p0.nameIdx), 0.0, 0.0, p0.pts[0], p0.pts[1])
        var along = 0.0
        var k = 0
        while (k < pieces.size) {
            val cur = pieces[k]
            along += cur.lengthM
            val next = pieces.getOrNull(k + 1) ?: break
            val lat = next.pts[0]; val lon = next.pts[1]
            if (next.roundabout && !cur.roundabout) {
                // شمارش خروجی‌ها تا بیرون آمدن از میدان
                var exits = 0
                var j = k + 1
                while (j < pieces.size && pieces[j].roundabout) {
                    if (j + 1 < pieces.size && !pieces[j + 1].roundabout) { exits++; break }
                    if (pieces[j].endNode >= 0 && exitsAt(pieces[j].endNode)) exits++
                    j++
                }
                steps += Step(Maneuver.ROUNDABOUT, nameOf(pieces.getOrNull(j + 1)?.nameIdx ?: -1), along, 0.0, lat, lon, exits.coerceAtLeast(1))
                for (q in k + 1..minOf(j, pieces.size - 1)) along += pieces[q].lengthM
                k = j + 1
                continue
            }
            if (cur.roundabout && next.roundabout) { k++; continue }
            val turn = turnAngle(endBearing(cur.pts), startBearing(next.pts))
            val m = classify(turn)
            val curName = nameOf(cur.nameIdx); val nextName = nameOf(next.nameIdx)
            // v3.5: پل/تونل کوتاه با نام جدا (مثل «پل کالج») وقتی بعدش همان خیابان ادامه دارد دستور نمی‌سازد
            var j = k + 1; var runLen = 0.0
            while (j < pieces.size && pieces[j].nameIdx == next.nameIdx) { runLen += pieces[j].lengthM; j++ }
            val after = pieces.getOrNull(j)?.let { nameOf(it.nameIdx) } ?: ""
            val shortDetour = runLen < 600 && (after == curName || (curName.isNotEmpty() && nextName.startsWith("پل ")))
            val nameChanged = nextName.isNotEmpty() && nextName != curName && !shortDetour
            val emit = when (m) {
                Maneuver.STRAIGHT -> nameChanged && next.lengthM > 60
                Maneuver.SLIGHT_LEFT, Maneuver.SLIGHT_RIGHT -> nameChanged
                else -> cur.lengthM > 3 || next.lengthM > 15
            }
            if (emit) steps += Step(m, nextName, along, 0.0, lat, lon)
            k++
        }
        val last = pieces.last()
        val total = pieces.sumOf { it.lengthM }
        steps += Step(Maneuver.ARRIVE, "", total, 0.0, last.pts[last.pts.size - 2], last.pts[last.pts.size - 1])
        // طول هر گام تا گام بعد
        return steps.mapIndexed { i, s -> s.copy(lengthM = (steps.getOrNull(i + 1)?.atM ?: s.atM) - s.atM) }
    }

    private val ORD = arrayOf("", "اول", "دوم", "سوم", "چهارم", "پنجم", "ششم", "هفتم", "هشتم")

    fun text(s: Step): String {
        val into = if (s.name.isNotEmpty()) " و وارد ${s.name} شوید" else ""
        return when (s.maneuver) {
            Maneuver.DEPART -> if (s.name.isNotEmpty()) "در ${s.name} حرکت کنید" else "حرکت کنید"
            Maneuver.STRAIGHT -> if (s.name.isNotEmpty()) "مستقیم به ${s.name} بروید" else "مستقیم ادامه دهید"
            Maneuver.SLIGHT_RIGHT -> "کمی به راست بروید$into"
            Maneuver.SLIGHT_LEFT -> "کمی به چپ بروید$into"
            Maneuver.RIGHT -> "به راست بپیچید$into"
            Maneuver.LEFT -> "به چپ بپیچید$into"
            Maneuver.SHARP_RIGHT -> "به‌تندی به راست بپیچید$into"
            Maneuver.SHARP_LEFT -> "به‌تندی به چپ بپیچید$into"
            Maneuver.UTURN -> "دور بزنید$into"
            Maneuver.ROUNDABOUT -> "وارد میدان شوید و از خروجی " +
                (ORD.getOrNull(s.exit)?.takeIf { it.isNotEmpty() } ?: "${s.exit}م") + " خارج شوید" +
                (if (s.name.isNotEmpty()) " به سمت ${s.name}" else "")
            Maneuver.ARRIVE -> "به مقصد رسیدید"
        }
    }

    /** فاصلهٔ گفتاری: «۳۰۰ متر»، «۱٫۲ کیلومتر» (ارقام فارسی برای نمایش و TTS) */
    fun spokenDistance(m: Double): String {
        val r = when {
            m >= 1000 -> {
                val km = Math.round(m / 100.0) / 10.0
                (if (km == Math.floor(km)) km.toLong().toString() else km.toString().replace('.', '٫')) + " کیلومتر"
            }
            m >= 100 -> "${(Math.round(m / 50.0) * 50)} متر"
            else -> "${(Math.round(m / 10.0) * 10).coerceAtLeast(10)} متر"
        }
        return faDigits(r)
    }

    fun faDigits(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(if (c in '0'..'9') ('۰' + (c - '0')) else c)
        return sb.toString()
    }
}
