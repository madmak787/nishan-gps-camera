package me.khanamir.nishan.core

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

enum class CoordFmt(val label: String) { DECIMAL("Decimal"), DMS("Deg min sec") }

object Geo {
    private const val OLC = "23456789CFGHJMPQRVWX"

    /** Open Location Code (Plus Code), 11 digits (about 3 m). Works offline. */
    fun plusCode(lat: Double, lon: Double): String {
        // Integer arithmetic, as in the reference implementation, to avoid float drift.
        val latSteps = 8000L * 5
        val lonSteps = 8000L * 4
        var la = floor(lat.coerceIn(-90.0, 90.0) * latSteps + 1e-6).toLong() + 90 * latSteps
        if (la >= 180 * latSteps) la = 180 * latSteps - 1
        var ln = floor(lon * lonSteps + 1e-6).toLong() + 180 * lonSteps
        ln = Math.floorMod(ln, 360 * lonSteps)
        val out = CharArray(11)
        out[10] = OLC[((la % 5) * 4 + ln % 4).toInt()]
        la /= 5; ln /= 4
        for (i in 4 downTo 0) {
            out[i * 2 + 1] = OLC[(ln % 20).toInt()]
            out[i * 2] = OLC[(la % 20).toInt()]
            la /= 20; ln /= 20
        }
        val s = String(out)
        return s.substring(0, 8) + "+" + s.substring(8)
    }

    fun shortPlus(lat: Double, lon: Double) = plusCode(lat, lon).substring(4)

    fun format(lat: Double, lon: Double, f: CoordFmt): String = when (f) {
        CoordFmt.DECIMAL -> String.format(Locale.US, "%.6f°, %.6f°", lat, lon)
        CoordFmt.DMS -> dms(lat, 'N', 'S') + "  " + dms(lon, 'E', 'W')
    }

    fun one(v: Double, isLat: Boolean, f: CoordFmt): String = when (f) {
        CoordFmt.DECIMAL -> String.format(Locale.US, "%.6f°", v)
        CoordFmt.DMS -> if (isLat) dms(v, 'N', 'S') else dms(v, 'E', 'W')
    }

    private fun dms(v: Double, pos: Char, neg: Char): String {
        val tenths = Math.round(abs(v) * 36000)
        val d = tenths / 36000
        val m = tenths % 36000 / 600
        val s = tenths % 600 / 10.0
        return String.format(Locale.US, "%d°%02d'%04.1f\"%c", d, m, s, if (v >= 0) pos else neg)
    }

    private val DIRS = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    fun compass(deg: Float): String {
        val d = ((deg % 360) + 360) % 360
        return "${d.roundToInt() % 360}° ${DIRS[((d + 22.5f) / 45f).toInt() % 8]}"
    }

    fun distance(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val r = PI / 180
        val a = sin((la2 - la1) * r / 2).pow(2) + cos(la1 * r) * cos(la2 * r) * sin((lo2 - lo1) * r / 2).pow(2)
        return 2 * 6371008.8 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    // Web-Mercator, in tile units at zoom z.
    fun tileX(lon: Double, z: Double) = (lon + 180) / 360 * 2.0.pow(z)
    fun tileY(lat: Double, z: Double): Double {
        val r = lat.coerceIn(-85.0511, 85.0511) * PI / 180
        return (1 - ln(tan(r) + 1 / cos(r)) / PI) / 2 * 2.0.pow(z)
    }
    fun lonOf(x: Double, z: Double) = x / 2.0.pow(z) * 360 - 180
    fun latOf(y: Double, z: Double) = atan(sinh(PI * (1 - 2 * y / 2.0.pow(z)))) * 180 / PI

    fun flag(cc: String): String {
        if (cc.length != 2 || !cc.all { it in 'A'..'Z' || it in 'a'..'z' }) return ""
        return cc.uppercase(Locale.US).map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    }

    fun mapsLink(lat: Double, lon: Double) =
        String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", lat, lon)
}
