package me.khanamir.nishan.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.util.LruCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import me.khanamir.nishan.BuildConfig
import me.khanamir.nishan.core.Geo
import me.khanamir.nishan.core.MapStyle
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor
import kotlin.math.roundToInt

private const val AGENT = "Phulwari/${BuildConfig.VERSION_NAME} (+https://github.com/madmak787/nishan-gps-camera)"

private fun get(url: String): ByteArray? = runCatching {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 8000; c.readTimeout = 10000
    c.setRequestProperty("User-Agent", AGENT)
    try { if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null } finally { c.disconnect() }
}.getOrNull()

/** Map tiles with a 30-day disk cache. Follows the OpenStreetMap tile policy: named agent, cache, credit, no bulk download. */
class Tiles(ctx: Context) {
    private val dir = File(ctx.filesDir, "tiles").apply { mkdirs() }
    private val mem = object : LruCache<String, Bitmap>(24 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount / 1024 }
    private val gate = Semaphore(4)
    private val busy = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()
    private val failed = ConcurrentHashMap<String, Long>()

    fun peek(s: MapStyle, z: Int, x: Int, y: Int): Bitmap? = mem.get("${s.name}_${z}_${x}_$y")

    suspend fun tile(s: MapStyle, z: Int, x: Int, y: Int): Bitmap? {
        val k = "${s.name}_${z}_${x}_$y"
        mem.get(k)?.let { return it }
        failed[k]?.let { if (System.currentTimeMillis() - it < 20_000) return null }
        val mine = CompletableDeferred<Bitmap?>()
        busy.putIfAbsent(k, mine)?.let { return it.await() }
        var out: Bitmap? = null
        try {
            out = gate.withPermit { withContext(Dispatchers.IO) { load(k, s, z, x, y) } }
            if (out != null) { mem.put(k, out); failed.remove(k) } else failed[k] = System.currentTimeMillis()
        } finally { busy.remove(k); mine.complete(out) }
        return out
    }

    private fun load(k: String, s: MapStyle, z: Int, x: Int, y: Int): Bitmap? {
        val f = File(dir, k)
        val stale = !f.exists() || System.currentTimeMillis() - f.lastModified() > 30L * 86_400_000
        if (stale) {
            val url = if (s == MapStyle.STREET) "https://tile.openstreetmap.org/$z/$x/$y.png"
            else "https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
            get(url)?.let { b ->
                val tmp = File(dir, "$k.tmp"); tmp.writeBytes(b); tmp.renameTo(f); trim()
            }
        }
        return if (f.exists()) BitmapFactory.decodeFile(f.path) else null
    }
    private var writes = 0
    private fun trim() {
        if (++writes % 60 != 0) return
        val all = dir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var size = all.sumOf { it.length() }
        for (f in all) { if (size < 80_000_000) break; size -= f.length(); f.delete() }
    }

    /** A 512 px map picture with the position exactly in the middle. Null when offline and not cached. */
    suspend fun picture(s: MapStyle, z: Int, lat: Double, lon: Double): Bitmap? = coroutineScope {
        val px = 512; val ts = 256
        val cx = Geo.tileX(lon, z.toDouble()) * ts; val cy = Geo.tileY(lat, z.toDouble()) * ts
        val x0 = cx - px / 2; val y0 = cy - px / 2
        val n = 1 shl z
        val jobs = buildList {
            for (ty in floor(y0 / ts).toInt()..floor((y0 + px) / ts).toInt())
                for (tx in floor(x0 / ts).toInt()..floor((x0 + px) / ts).toInt())
                    if (ty in 0 until n) add(async { Triple(tx, ty, tile(s, z, Math.floorMod(tx, n), ty)) })
        }
        val got = jobs.awaitAll()
        if (got.any { it.third == null }) return@coroutineScope null
        Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { out ->
            val c = Canvas(out)
            for ((tx, ty, b) in got) c.drawBitmap(b!!, (tx * ts - x0).toFloat(), (ty * ts - y0).toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }
}

data class Weather(val temp: String, val aqi: String, val at: Long, val lat: Double, val lon: Double)

object WeatherApi {
    private val words = mapOf(0 to "Clear", 1 to "Mostly clear", 2 to "Partly cloudy", 3 to "Cloudy", 45 to "Fog", 48 to "Fog",
        51 to "Drizzle", 53 to "Drizzle", 55 to "Drizzle", 56 to "Drizzle", 57 to "Drizzle", 61 to "Light rain", 63 to "Rain", 65 to "Heavy rain",
        66 to "Rain", 67 to "Rain", 71 to "Snow", 73 to "Snow", 75 to "Snow", 77 to "Snow", 80 to "Showers", 81 to "Showers",
        82 to "Heavy showers", 85 to "Snow", 86 to "Snow", 95 to "Thunderstorm", 96 to "Thunderstorm", 99 to "Thunderstorm")

    /** Only a position rounded to about 1 km is sent. */
    suspend fun now(lat: Double, lon: Double, wantAqi: Boolean): Weather? = withContext(Dispatchers.IO) {
        val q = String.format(Locale.US, "latitude=%.2f&longitude=%.2f", lat, lon)
        val temp = get("https://api.open-meteo.com/v1/forecast?$q&current=temperature_2m,weather_code")?.let { b ->
            runCatching {
                val c = JSONObject(String(b)).getJSONObject("current")
                "${c.getDouble("temperature_2m").roundToInt()}°C ${words[c.getInt("weather_code")] ?: ""}".trim()
            }.getOrNull()
        }
        val aqi = if (!wantAqi) null else get("https://air-quality-api.open-meteo.com/v1/air-quality?$q&current=us_aqi")?.let { b ->
            runCatching { JSONObject(String(b)).getJSONObject("current").getInt("us_aqi").toString() }.getOrNull()
        }
        if (temp == null && aqi == null) null else Weather(temp ?: "", aqi ?: "", System.currentTimeMillis(), lat, lon)
    }
}
