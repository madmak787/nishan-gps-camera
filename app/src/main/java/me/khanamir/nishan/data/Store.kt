package me.khanamir.nishan.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.content.edit
import me.khanamir.nishan.core.Activities
import me.khanamir.nishan.core.FolderBy
import me.khanamir.nishan.core.Ratio
import me.khanamir.nishan.core.Record
import me.khanamir.nishan.core.Spot
import me.khanamir.nishan.core.StampStyle
import me.khanamir.nishan.core.Tune
import me.khanamir.nishan.core.enumOf
import org.json.JSONObject

class Store(ctx: Context) : SQLiteOpenHelper(ctx, "nishan.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE photo(id INTEGER PRIMARY KEY AUTOINCREMENT, taken INTEGER NOT NULL, json TEXT NOT NULL)")
        db.execSQL("CREATE TABLE spot(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, lat REAL NOT NULL, lon REAL NOT NULL, radius INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit

    fun photos(): List<Record> = readableDatabase.rawQuery("SELECT id, json FROM photo ORDER BY taken DESC, id DESC", null).use { c ->
        buildList { while (c.moveToNext()) runCatching { add(Record.of(c.getLong(0), JSONObject(c.getString(1)))) } }
    }
    fun save(r: Record): Record {
        val v = ContentValues().apply { put("taken", r.taken); put("json", r.json().toString()) }
        return if (r.id == 0L) r.copy(id = writableDatabase.insertOrThrow("photo", null, v))
        else r.also { writableDatabase.update("photo", v, "id=?", arrayOf(r.id.toString())) }
    }
    fun delete(id: Long) { writableDatabase.delete("photo", "id=?", arrayOf(id.toString())) }

    fun spots(): List<Spot> = readableDatabase.rawQuery("SELECT id,name,lat,lon,radius FROM spot ORDER BY name", null).use { c ->
        buildList { while (c.moveToNext()) add(Spot(c.getLong(0), c.getString(1), c.getDouble(2), c.getDouble(3), c.getInt(4))) }
    }
    fun addSpot(s: Spot): Spot {
        val v = ContentValues().apply { put("name", s.name); put("lat", s.lat); put("lon", s.lon); put("radius", s.radius) }
        return s.copy(id = writableDatabase.insertOrThrow("spot", null, v))
    }
    fun deleteSpot(id: Long) { writableDatabase.delete("spot", "id=?", arrayOf(id.toString())) }
}

data class Settings(
    val style: StampStyle = StampStyle(),
    val filter: String = "none",
    val work: String = "", val present: String = "", val centre: String = "", val code: String = "",
    val daily: List<String> = Activities.daily, val hindi: Boolean = true, val setup: Boolean = false,
    /** Longest side of the saved photo. */
    val photoSize: Int = 2048,
    val note: String = "", val person: String = "",
    val ratio: Ratio = Ratio.R34, val grid: Boolean = false, val level: Boolean = false,
    val timer: Int = 0, val flash: Int = 0,
    val keepClean: Boolean = true, val folderBy: FolderBy = FolderBy.PLACE_WORK,
    val logo: String = "", val seen: Boolean = false,
) {
    fun json(): JSONObject = JSONObject().put("style", style.json()).put("filter", filter).put("work", work).put("present", present).put("centre", centre).put("code", code)
        .put("daily", daily.joinToString(",")).put("hindi", hindi).put("setup", setup).put("photoSize", photoSize)
        .put("note", note).put("person", person).put("ratio", ratio.name).put("grid", grid).put("level", level)
        .put("timer", timer).put("flash", flash).put("keepClean", keepClean).put("folderBy", folderBy.name)
        .put("logo", logo).put("seen", seen)
    val tune get() = Tune(filter)
    companion object {
        fun of(j: JSONObject): Settings { val d = Settings(); return Settings(
            StampStyle.of(j.optJSONObject("style")), j.optString("filter", "none"), j.optString("work"), j.optString("present"), j.optString("centre"), j.optString("code"),
            if (j.has("daily")) j.getString("daily").split(",").filter { it.isNotBlank() } else d.daily, j.optBoolean("hindi", true), j.optBoolean("setup"),
            j.optInt("photoSize", d.photoSize).coerceIn(1280, 4096), j.optString("note"),
            j.optString("person"), enumOf(j.optString("ratio"), d.ratio), j.optBoolean("grid"), j.optBoolean("level"),
            j.optInt("timer"), j.optInt("flash"), j.optBoolean("keepClean", true), enumOf(j.optString("folderBy"), d.folderBy),
            j.optString("logo"), j.optBoolean("seen")) }
    }
}

class SettingsStore(ctx: Context) {
    private val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun load(): Settings = runCatching { Settings.of(JSONObject(p.getString("json", "{}")!!)) }.getOrDefault(Settings())
    fun save(s: Settings) = p.edit { putString("json", s.json().toString()) }
}
