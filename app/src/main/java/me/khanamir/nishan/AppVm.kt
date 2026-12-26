package me.khanamir.nishan

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.khanamir.nishan.core.Fix
import me.khanamir.nishan.core.Geo
import me.khanamir.nishan.core.Lang
import me.khanamir.nishan.core.MapStyle
import me.khanamir.nishan.core.Place
import me.khanamir.nishan.core.Record
import me.khanamir.nishan.core.Seal
import me.khanamir.nishan.core.Spot
import me.khanamir.nishan.core.StampStyle
import me.khanamir.nishan.core.TimeSource
import me.khanamir.nishan.core.Tune
import me.khanamir.nishan.core.Words
import me.khanamir.nishan.core.photosWord
import me.khanamir.nishan.core.tr
import me.khanamir.nishan.data.ExportKind
import me.khanamir.nishan.data.Exporter
import me.khanamir.nishan.data.Locator
import me.khanamir.nishan.data.PhoneKey
import me.khanamir.nishan.data.Pictures
import me.khanamir.nishan.data.Settings
import me.khanamir.nishan.data.SettingsStore
import me.khanamir.nishan.data.Store
import me.khanamir.nishan.data.Tiles
import me.khanamir.nishan.data.Weather
import me.khanamir.nishan.data.WeatherApi
import me.khanamir.nishan.data.near
import me.khanamir.nishan.render.Assets
import me.khanamir.nishan.render.StampRenderer
import java.io.ByteArrayInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

class App : Application()

sealed interface Screen {
    data object Camera : Screen
    data object Library : Screen
    data object StampEditor : Screen
    data object Settings : Screen
    data object Check : Screen
    data class Photo(val id: Long) : Screen
    data class Edit(val id: Long) : Screen
}

private data class MapKey(val s: MapStyle, val z: Int, val lat: Double, val lon: Double)

class AppVm(app: Application) : AndroidViewModel(app) {
    private val ctx: Context get() = getApplication()
    private val store = Store(app)
    private val prefs = SettingsStore(app)
    val renderer = StampRenderer(app)
    val pics = Pictures(app, renderer)
    val tiles = Tiles(app)
    val locator = Locator(app)
    private val exporter = Exporter(app, pics)

    var settings by mutableStateOf(prefs.load().also { Words.hi = it.hindi }); private set
    val photos = mutableStateListOf<Record>()
    val spots = mutableStateListOf<Spot>()
    val stack = mutableStateListOf<Screen>(Screen.Camera)
    val screen get() = stack.last()

    var place by mutableStateOf<Place?>(null); private set
    private var placeAt: Fix? = null
    private var placeLang: Lang? = null
    var weather by mutableStateOf<Weather?>(null); private set
    var map by mutableStateOf<Bitmap?>(null); private set
    private var mapKey: MapKey? = null
    var logo by mutableStateOf<Bitmap?>(null); private set

    var working by mutableIntStateOf(0); private set
    var progress by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null)
    /** Bumped when a photo's pixels change so that thumbnails reload. */
    var version by mutableIntStateOf(0); private set

    private val saveLock = Mutex()
    private var loop: Job? = null

    init {
        viewModelScope.launch {
            val (p, s) = withContext(Dispatchers.IO) { store.photos() to store.spots() }
            photos.addAll(p); spots.addAll(s)
            logo = withContext(Dispatchers.IO) { loadLogo() }
        }
    }

    fun open(s: Screen) { if (stack.last() != s) stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun set(f: (Settings) -> Settings) { val n = f(settings); if (n != settings) { settings = n; Words.hi = n.hindi; prefs.save(n) } }
    fun style(f: (StampStyle) -> StampStyle) = set { it.copy(style = f(it.style)) }

    // ---------- live position, address, map, weather ----------

    fun startLive() {
        locator.start()
        if (loop?.isActive == true) return
        loop = viewModelScope.launch { while (true) { if (locator.changed()) { locator.stop(); locator.start() }; runCatching { refresh() }.onFailure { if (it is CancellationException) throw it }; delay(1200) } }
    }
    fun restartLive() { locator.stop(); startLive() }
    /** The system "turn on location" prompt is offered by itself once each time the app opens. */
    var offeredLocation = false
    fun stopLive() { loop?.cancel(); loop = null; locator.stop() }

    private var placeTry = 0L; private var mapTry = 0L; private var weatherTry = 0L
    private suspend fun refresh() {
        val f = locator.fix ?: return
        val s = settings.style
        val now = System.currentTimeMillis()
        val pa = placeAt
        if ((pa == null || !near(f, pa.lat, pa.lon, 25.0) || placeLang != s.lang) && now - placeTry > 4000) {
            placeTry = now
            val p = locator.place(f.lat, f.lon, s.lang)
            if (p != null) { place = p; placeAt = f; placeLang = s.lang }
            else if (pa != null && !near(f, pa.lat, pa.lon, 250.0)) { place = null; placeAt = null }
        }
        val k = mapKey
        if ((k == null || k.s != s.mapStyle || k.z != s.zoom || !near(f, k.lat, k.lon, 12.0)) && now - mapTry > 2500) {
            mapTry = now
            val m = tiles.picture(s.mapStyle, s.zoom, f.lat, f.lon)
            if (m != null) { map = m; mapKey = MapKey(s.mapStyle, s.zoom, f.lat, f.lon) }
            else if (k != null && (k.s != s.mapStyle || !near(f, k.lat, k.lon, 100.0))) { map = null; mapKey = null }
        }
        val w = weather
        val wants = s.weather || s.aqi
        if (wants && (w == null || now - w.at > 20 * 60_000 || !near(f, w.lat, w.lon, 4000.0) || (s.aqi && w.aqi.isEmpty())) && now - weatherTry > 60_000) {
            weatherTry = now
            WeatherApi.now(f.lat, f.lon, s.aqi)?.let { weather = it }
        }
    }

    fun spotAt(f: Fix?): Spot? = f?.let { x ->
        spots.map { it to Geo.distance(x.lat, x.lon, it.lat, it.lon) }.filter { it.second <= it.first.radius }.minByOrNull { it.second }?.first
    }

    /** What a photo taken right now would say. */
    fun live(): Record {
        val f = locator.current()
        val (t, src) = locator.now()
        val st = settings
        val placeOk = f != null && placeAt?.let { near(f, it.lat, it.lon, 250.0) } == true
        val w = weather?.takeIf { f != null && near(f, it.lat, it.lon, 8000.0) && System.currentTimeMillis() - it.at < 3_600_000 }
        return Record(taken = t, lat = f?.lat, lon = f?.lon, acc = f?.acc, alt = f?.alt, bearing = locator.bearing,
            place = if (placeOk) place ?: Place() else Place(), spot = spotAt(f)?.name ?: "", work = st.work, present = st.present, centre = st.centre, code = st.code, note = st.note, person = st.person,
            temp = w?.temp ?: "", aqi = w?.aqi ?: "", timeSource = src, mock = f?.mock == true, tune = st.tune, style = st.style)
    }

    // ---------- taking and changing photos ----------

    private suspend fun assets(r: Record): Assets {
        val m = if (r.hasFix && r.style.map && r.style.template != me.khanamir.nishan.core.Template.CLOCK)
            withTimeoutOrNull(8000) { tiles.picture(r.style.mapStyle, r.style.zoom, r.lat!!, r.lon!!) } else null
        return Assets(m, if (r.style.logo) logo else null)
    }

    fun shoot(jpeg: ByteArray, rotation: Int, r0: Record, front: Boolean) {
        val ratio = settings.ratio.v; val by = settings.folderBy; val keep = settings.keepClean; val size = settings.photoSize
        val liveMap = map.takeIf { r0.hasFix && mapKey?.let { k -> k.s == r0.style.mapStyle && k.z == r0.style.zoom && Geo.distance(k.lat, k.lon, r0.lat!!, r0.lon!!) < 40 } == true }
        working++
        viewModelScope.launch {
            try {
                saveLock.withLock {
                    var r = if (front) r0.copy(bearing = null) else r0
                    // Shutter pressed before the first position came in: give it a few seconds.
                    if (!r.hasFix && locator.enabled && locator.permission != Locator.Permission.NONE) {
                        message = tr("Waiting for the location")
                        withTimeoutOrNull(12_000) { while (locator.current() == null) delay(250) }
                        locator.current()?.let { f -> r = r.copy(lat = f.lat, lon = f.lon, acc = f.acc, alt = f.alt, mock = f.mock, spot = spotAt(f)?.name ?: "") }
                    }
                    if (!r.hasFix) message = tr("Saved without a location")
                    if (r.hasFix && !r.place.known) locator.place(r.lat!!, r.lon!!, r.style.lang)?.let { r = r.copy(place = it) }
                    val a = if (liveMap != null) Assets(liveMap, if (r.style.logo) logo else null) else assets(r)
                    val saved = withContext(Dispatchers.Default) {
                        val clean = pics.decode(jpeg, rotation, size)?.let { pics.crop(it, ratio) } ?: error("The camera sent an unreadable photo")
                        val x = pics.save(clean, r, a, by, keep); clean.recycle(); store.save(x)
                    }
                    photos.add(0, saved)
                }
            } catch (e: CancellationException) { throw e } catch (e: Throwable) { message = "${tr(tr("Photo not saved"))}: ${e.message ?: "unknown problem"}" }
            finally { working-- }
        }
    }

    private suspend fun redo(r: Record, new: Record): Record {
        val f = pics.cleanFile(r) ?: error("There is no clean copy of this photo to edit")
        val a = assets(new)
        return withContext(Dispatchers.Default) {
            val clean = pics.decode(f.readBytes()) ?: error("The clean copy cannot be read")
            val x = pics.save(clean, new, a, settings.folderBy, true); clean.recycle()
            store.save(x); pics.delete(r, false); x
        }
    }

    fun edit(id: Long, style: StampStyle, tune: Tune, note: String, work: String, present: String, hide: List<me.khanamir.nishan.core.Hide>, done: () -> Unit) {
        val r = photos.firstOrNull { it.id == id } ?: return
        working++
        viewModelScope.launch {
            try {
                saveLock.withLock {
                    var n = r.copy(style = style, tune = tune, note = note, work = work, present = present, hide = hide, edited = true)
                    if (n.hasFix && style.lang != r.style.lang) locator.place(n.lat!!, n.lon!!, style.lang)?.let { n = n.copy(place = it) }
                    val x = redo(r, n)
                    val i = photos.indexOfFirst { it.id == id }; if (i >= 0) photos[i] = x
                    version++
                }
                done()
            } catch (e: CancellationException) { throw e } catch (e: Throwable) { message = "${tr(tr("Not changed"))}: ${e.message}" }
            finally { working-- }
        }
    }

    val pending get() = photos.filter { it.hasFix && !it.place.known && it.clean.isNotBlank() }

    fun fillAddresses() {
        val list = pending; if (list.isEmpty() || progress != null) return
        viewModelScope.launch {
            var ok = 0
            try {
                list.forEachIndexed { i, r ->
                    progress = if (Words.hi) "पता जुड़ रहा है: ${i + 1} / ${list.size}" else "Adding addresses, ${i + 1} of ${list.size}"
                    val p = locator.place(r.lat!!, r.lon!!, r.style.lang, 3) ?: return@forEachIndexed
                    saveLock.withLock {
                        val x = redo(r, r.copy(place = p))
                        val k = photos.indexOfFirst { it.id == r.id }; if (k >= 0) photos[k] = x
                        version++; ok++
                    }
                }
                android.util.Log.i("Phulwari", "addresses added: $ok of ${list.size}")
                message = if (ok == 0) tr("No address found. Check your internet connection.") else if (Words.hi) "$ok फोटो में पता जुड़ा" else "Address added to ${photosWord(ok)}"
            } catch (e: CancellationException) { throw e } catch (e: Throwable) { message = "${tr(tr("Not changed"))}: ${e.message}" }
            finally { progress = null }
        }
    }

    fun delete(ids: Set<Long>) {
        val gone = photos.filter { it.id in ids }
        photos.removeAll { it.id in ids }
        viewModelScope.launch(Dispatchers.IO) { gone.forEach { pics.delete(it, true); store.delete(it.id) } }
    }

    /** Drops entries whose file was deleted in another gallery app. */
    fun sweep() {
        val now = photos.toList()
        viewModelScope.launch {
            val gone = withContext(Dispatchers.IO) { now.filter { it.uri.isNotBlank() && !pics.exists(it) } }
            // If everything seems missing, storage is probably not ready. Keep the library.
            if (gone.isEmpty() || (gone.size == now.size && now.size > 3)) return@launch
            val ids = gone.map { it.id }.toSet()
            photos.removeAll { p -> gone.any { it.id == p.id && it.uri == p.uri } }
            withContext(Dispatchers.IO) { gone.forEach { pics.cleanFile(it)?.delete() }; ids.forEach(store::delete) }
        }
    }

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var ok = 0; var noGps = 0
            uris.forEachIndexed { i, u ->
                progress = "${i + 1} / ${uris.size}"
                try {
                    val b = withContext(Dispatchers.IO) { pics.read(u) } ?: return@forEachIndexed
                    val e = withContext(Dispatchers.IO) { ExifInterface(ByteArrayInputStream(b)) }
                    val ll = e.latLong?.takeIf { it[0] != 0.0 || it[1] != 0.0 }
                    val d = (e.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: e.getAttribute(ExifInterface.TAG_DATETIME))
                        ?.let { runCatching { SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(it)?.time }.getOrNull() }
                    if (ll == null) noGps++
                    var r = Record(taken = d ?: System.currentTimeMillis(), lat = ll?.get(0), lon = ll?.get(1),
                        work = settings.work, centre = settings.centre, code = settings.code, person = settings.person, note = settings.note, timeSource = TimeSource.PHOTO, imported = true,
                        tune = settings.tune, style = if (d == null) settings.style.copy(date = false) else settings.style)
                    if (r.hasFix) r = r.copy(place = locator.place(r.lat!!, r.lon!!, r.style.lang) ?: Place(),
                        spot = spotAt(Fix(r.lat!!, r.lon!!, 0f, null, 0))?.name ?: "")
                    val a = assets(r)
                    saveLock.withLock {
                        val x = withContext(Dispatchers.Default) {
                            val c = pics.decode(b, maxSide = settings.photoSize) ?: error("unreadable")
                            pics.save(c, r, a, settings.folderBy, true).also { c.recycle() }.let(store::save)
                        }
                        val at = photos.indexOfFirst { it.taken <= x.taken }; if (at < 0) photos.add(x) else photos.add(at, x)
                    }
                    ok++
                } catch (e: CancellationException) { throw e } catch (_: Throwable) { }
            }
            progress = null
            message = if (Words.hi) "${uris.size} में से $ok फोटो जुड़ी" + (if (noGps > 0) "। $noGps में लोकेशन नहीं थी।" else "") else "$ok of ${uris.size} imported" + if (noGps > 0) ". $noGps had no location inside, so the stamp says so." else ""
        }
    }

    // ---------- places, logo, export, check ----------

    /** Names the current place and re-files nothing already taken: old photos keep what they said. */
    fun addSpot(name: String, lat: Double, lon: Double, radius: Int) {
        val n = name.trim(); if (n.isEmpty()) return
        viewModelScope.launch { spots.add(withContext(Dispatchers.IO) { store.addSpot(Spot(0, n, lat, lon, radius)) }) }
    }
    fun removeSpot(s: Spot) { spots.remove(s); viewModelScope.launch(Dispatchers.IO) { store.deleteSpot(s.id) } }

    private fun loadLogo(): Bitmap? = settings.logo.takeIf { it.isNotBlank() }?.let { BitmapFactory.decodeFile(File(ctx.filesDir, it).path) }
    fun pickLogo(u: Uri?) {
        u ?: return
        viewModelScope.launch {
            val b = withContext(Dispatchers.IO) {
                runCatching {
                    val src = pics.read(u)?.let { pics.decode(it, maxSide = 512) } ?: return@runCatching null
                    File(ctx.filesDir, "logo.png").outputStream().use { src.compress(Bitmap.CompressFormat.PNG, 100, it) }; src
                }.getOrNull()
            }
            if (b == null) message = tr("That picture could not be used") else { logo = b; set { it.copy(logo = "logo.png") }; style { it.copy(logo = true) } }
        }
    }
    fun clearLogo() { logo = null; set { it.copy(logo = "") }; File(ctx.filesDir, "logo.png").delete() }

    fun export(kind: ExportKind, ids: Set<Long>, title: String, ready: (Intent) -> Unit) {
        val list = photos.filter { it.id in ids }.sortedBy { it.taken }
        if (list.isEmpty() || progress != null) return
        if (kind == ExportKind.PDF && list.size > 100) { message = tr("A PDF report can hold 100 photos. Select fewer."); return }
        if (kind == ExportKind.KMZ && list.none { it.hasFix }) { message = tr("None of these photos has a location"); return }
        progress = "${tr(kind.label)}…"
        viewModelScope.launch {
            try {
                val uri = withContext(Dispatchers.IO) { exporter.run(kind, list, title) { n -> viewModelScope.launch { if (progress != null) progress = "${tr(kind.label)}: $n / ${list.size}" } } }
                message = tr("Saved in Download/Phulwari")
                ready(send(uri, kind.mime))
            } catch (e: CancellationException) { throw e } catch (e: Throwable) { message = "${tr(tr("Export failed"))}: ${e.message}" }
            finally { progress = null }
        }
    }

    /** Months that have photos, newest first, as "2026-12". */
    val months get() = photos.map { monthKey(it.taken) }.distinct().sortedDescending()

    fun monthReport(month: String, ready: (Intent) -> Unit) {
        val list = photos.filter { monthKey(it.taken) == month }.sortedBy { it.taken }
        if (list.isEmpty() || progress != null) return
        progress = "${tr(tr("Month report"))}…"
        val st = settings
        viewModelScope.launch {
            try {
                val uri = withContext(Dispatchers.IO) { exporter.month(list, st.centre, st.code, st.person) }
                message = tr(tr("Saved in Download/Phulwari"))
                ready(send(uri, "application/pdf"))
            } catch (e: CancellationException) { throw e } catch (e: Throwable) { message = "${tr(tr("Export failed"))}: ${e.message}" }
            finally { progress = null }
        }
    }
    private fun send(uri: Uri, mime: String) = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).also { it.clipData = ClipData.newRawUri(null, uri) }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    fun share(ids: Set<Long>): Intent {
        val u = ArrayList(photos.filter { it.id in ids }.map { Uri.parse(it.uri) })
        val i = if (u.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, u[0]) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, u)
        i.clipData = ClipData.newRawUri(null, u[0]).also { c -> u.drop(1).forEach { c.addItem(ClipData.Item(it)) } }
        return i.setType("image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    suspend fun check(u: Uri): Seal.Result? = withContext(Dispatchers.IO) {
        pics.read(u)?.let { Seal.check(it, runCatching { PhoneKey.public() }.getOrNull()) }
    }
}

fun monthKey(t: Long): String = SimpleDateFormat("yyyy-MM", Locale.US).format(java.util.Date(t))
