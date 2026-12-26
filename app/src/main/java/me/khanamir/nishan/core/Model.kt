package me.khanamir.nishan.core

import org.json.JSONObject

/** One position reading, already checked for age. */
data class Fix(
    val lat: Double, val lon: Double, val acc: Float, val alt: Double?,
    val time: Long, val mock: Boolean = false,
)

data class Place(
    val address: String = "", val area: String = "", val city: String = "",
    val state: String = "", val country: String = "", val cc: String = "", val pin: String = "",
) {
    val known get() = address.isNotBlank() || area.isNotBlank() || state.isNotBlank()
    val title: String get() = listOf(area.ifBlank { city }, state, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
    fun json() = JSONObject().put("a", address).put("r", area).put("c", city).put("s", state)
        .put("n", country).put("cc", cc).put("p", pin)
    companion object {
        fun of(j: JSONObject?) = if (j == null) Place() else Place(
            j.optString("a"), j.optString("r"), j.optString("c"), j.optString("s"),
            j.optString("n"), j.optString("cc"), j.optString("p"))
    }
}

/** A place the user named, e.g. "Medical store". Photos inside the radius are filed under it. */
data class Spot(val id: Long, val name: String, val lat: Double, val lon: Double, val radius: Int = 60)

enum class Template(val label: String) {
    CARD("Map card"), TICKET("Ticket"), CLOCK("Big clock"), REGISTER("Register"),
    POSTMARK("Postmark"), STRIP("Strip"), MINIMAL("Minimal")
}
enum class MapStyle(val label: String) { SATELLITE("Satellite"), STREET("Street") }
enum class Lang(val label: String, val tag: String) { EN("English", "en"), HI("हिन्दी", "hi") }
enum class Ratio(val label: String, val v: Float) { R34("3:4", 3f / 4), R916("9:16", 9f / 16), R11("1:1", 1f) }
enum class TimeSource(val label: String) {
    NETWORK("Network time"), SATELLITE("Satellite time"), PHONE("Phone clock"), PHOTO("From the photo")
}
enum class FolderBy(val label: String) { PLACE_WORK("Place and work"), PLACE("Place"), PLACE_DATE("Place and date") }

data class Tune(val filter: String = "none", val bright: Float = 0f, val contrast: Float = 0f, val sat: Float = 0f, val warm: Float = 0f) {
    val plain get() = this == Tune()
    fun json() = JSONObject().put("f", filter).put("b", bright.toDouble()).put("c", contrast.toDouble())
        .put("s", sat.toDouble()).put("w", warm.toDouble())
    companion object {
        fun of(j: JSONObject?) = if (j == null) Tune() else Tune(j.optString("f", "none"),
            j.optDouble("b", 0.0).toFloat(), j.optDouble("c", 0.0).toFloat(),
            j.optDouble("s", 0.0).toFloat(), j.optDouble("w", 0.0).toFloat())
    }
}

data class StampStyle(
    val template: Template = Template.CARD,
    val mapStyle: MapStyle = MapStyle.SATELLITE,
    val zoom: Int = 17,
    val coord: CoordFmt = CoordFmt.DECIMAL,
    val lang: Lang = Lang.HI,
    val h24: Boolean = false,
    val top: Boolean = false,
    val scale: Float = 1f,
    val opacity: Float = .62f,
    val accent: Int = 0xFFFF6A2B.toInt(),
    val map: Boolean = true, val address: Boolean = true, val coords: Boolean = true,
    val plus: Boolean = false, val date: Boolean = true, val alt: Boolean = false,
    val acc: Boolean = true, val bearing: Boolean = false, val weather: Boolean = false,
    val aqi: Boolean = false, val qr: Boolean = false, val logo: Boolean = true,
) {
    fun json(): JSONObject = JSONObject().put("template", template.name).put("mapStyle", mapStyle.name)
        .put("zoom", zoom).put("coord", coord.name).put("lang", lang.name).put("h24", h24).put("top", top)
        .put("scale", scale.toDouble()).put("opacity", opacity.toDouble()).put("accent", accent)
        .put("map", map).put("address", address).put("coords", coords).put("plus", plus).put("date", date)
        .put("alt", alt).put("acc", acc).put("bearing", bearing).put("weather", weather).put("aqi", aqi)
        .put("qr", qr).put("logo", logo)

    companion object {
        fun of(j: JSONObject?): StampStyle {
            val d = StampStyle(); if (j == null) return d
            return StampStyle(
                enumOf(j.optString("template"), d.template), enumOf(j.optString("mapStyle"), d.mapStyle),
                j.optInt("zoom", d.zoom).coerceIn(12, 19), enumOf(j.optString("coord"), d.coord),
                enumOf(j.optString("lang"), d.lang), j.optBoolean("h24", d.h24), j.optBoolean("top", d.top),
                j.optDouble("scale", 1.0).toFloat().coerceIn(.7f, 1.5f), j.optDouble("opacity", .62).toFloat().coerceIn(0f, 1f),
                j.optInt("accent", d.accent), j.optBoolean("map", d.map), j.optBoolean("address", d.address),
                j.optBoolean("coords", d.coords), j.optBoolean("plus", d.plus), j.optBoolean("date", d.date),
                j.optBoolean("alt", d.alt), j.optBoolean("acc", d.acc), j.optBoolean("bearing", d.bearing),
                j.optBoolean("weather", d.weather), j.optBoolean("aqi", d.aqi), j.optBoolean("qr", d.qr),
                j.optBoolean("logo", d.logo))
        }
    }
}

inline fun <reified T : Enum<T>> enumOf(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default

data class Hide(val x: Float, val y: Float, val r: Float)

/** Everything known about a photo. The stamp is drawn from this, never from free-typed coordinates. */
data class Record(
    val id: Long = 0,
    val uri: String = "",
    val name: String = "",
    val clean: String = "",
    val taken: Long = 0,
    val lat: Double? = null, val lon: Double? = null, val acc: Float? = null, val alt: Double? = null,
    val bearing: Float? = null,
    val place: Place = Place(),
    /** Activity id from [Activities], or empty. */
    val work: String = "", val present: String = "", val centre: String = "", val code: String = "",
    val spot: String = "", val note: String = "", val person: String = "",
    val temp: String = "", val aqi: String = "",
    val timeSource: TimeSource = TimeSource.PHONE,
    val mock: Boolean = false, val imported: Boolean = false, val edited: Boolean = false,
    val tune: Tune = Tune(), val style: StampStyle = StampStyle(),
    /** Hidden faces: x, y as a share of width and height, radius as a share of the short side. */
    val hide: List<Hide> = emptyList(),
    val folder: String = "", val w: Int = 0, val h: Int = 0,
) {
    val hasFix get() = lat != null && lon != null

    fun json(): JSONObject = JSONObject().put("uri", uri).put("name", name).put("clean", clean).put("taken", taken)
        .put("lat", lat ?: JSONObject.NULL).put("lon", lon ?: JSONObject.NULL)
        .put("acc", acc?.toDouble() ?: JSONObject.NULL).put("alt", alt ?: JSONObject.NULL)
        .put("bearing", bearing?.toDouble() ?: JSONObject.NULL).put("place", place.json())
        .put("spot", spot).put("work", work).put("present", present).put("centre", centre).put("code", code).put("note", note).put("person", person)
        .put("temp", temp).put("aqi", aqi).put("ts", timeSource.name).put("mock", mock)
        .put("imported", imported).put("edited", edited).put("tune", tune.json()).put("style", style.json())
        .put("folder", folder).put("w", w).put("h", h)
        .put("hide", org.json.JSONArray().also { a -> hide.forEach { a.put(org.json.JSONArray().put(it.x.toDouble()).put(it.y.toDouble()).put(it.r.toDouble())) } })

    companion object {
        private fun JSONObject.dbl(k: String): Double? = if (!has(k) || isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }
        fun of(id: Long, j: JSONObject) = Record(
            id, j.optString("uri"), j.optString("name"), j.optString("clean"), j.optLong("taken"),
            j.dbl("lat"), j.dbl("lon"), j.dbl("acc")?.toFloat(), j.dbl("alt"), j.dbl("bearing")?.toFloat(),
            Place.of(j.optJSONObject("place")), j.optString("work"), j.optString("present"), j.optString("centre"), j.optString("code"), j.optString("spot"), j.optString("note"),
            j.optString("person"), j.optString("temp"), j.optString("aqi"), enumOf(j.optString("ts"), TimeSource.PHONE),
            j.optBoolean("mock"), j.optBoolean("imported"), j.optBoolean("edited"),
            Tune.of(j.optJSONObject("tune")), StampStyle.of(j.optJSONObject("style")),
            j.optJSONArray("hide")?.let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { Hide(it.getDouble(0).toFloat(), it.getDouble(1).toFloat(), it.getDouble(2).toFloat()) } } } ?: emptyList(),
            j.optString("folder"), j.optInt("w"), j.optInt("h"))
    }
}

object Folders {
    const val ROOT = "Phulwari"

    /** Safe for every Android file system; keeps Devanagari and other scripts. */
    fun clean(s: String) = s.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ")
        .trim().trim('.').trim().take(60).trim()

    fun forPhoto(r: Record, by: FolderBy, day: String): String {
        val place = when {
            !r.hasFix -> listOf("No location")
            !r.place.known && r.spot.isBlank() -> listOf("Address pending")
            else -> listOf(r.place.state, r.place.area.ifBlank { r.place.city }, r.spot)
        }
        val parts = when (by) {
            FolderBy.PLACE -> place
            FolderBy.PLACE_DATE -> place + day
            FolderBy.PLACE_WORK -> place + (if (r.work.isBlank()) "" else Activities.name(r.work, r.style.lang == Lang.HI))
        }
        return (listOf(ROOT) + parts).map(::clean).filter { it.isNotEmpty() }.joinToString("/")
    }
}
