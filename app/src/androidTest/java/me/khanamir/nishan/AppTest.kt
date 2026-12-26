package me.khanamir.nishan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import me.khanamir.nishan.core.*
import me.khanamir.nishan.data.*
import me.khanamir.nishan.render.*
import org.junit.Assert.*
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AppTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx = ins.targetContext
    private val out = File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() }
    private fun put(b: Bitmap, n: String) = File(out, "$n.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 86, it) }

    private fun scene(w: Int, h: Int, seed: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h * .6f, Color.rgb(96, 150 + seed * 12, 200), Color.rgb(226, 222, 205), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        p.color = Color.rgb(193 - seed * 20, 140, 92 + seed * 25); c.drawRect(w * .15f, h * .3f, w * .85f, h * .78f, p)
        p.color = Color.rgb(70, 48, 40); for (i in 0..3) c.drawRoundRect(w * (.2f + i * .16f), h * .42f, w * (.3f + i * .16f), h * .72f, w * .05f, w * .05f, p)
        p.color = Color.rgb(120, 126, 104); c.drawRect(0f, h * .76f, w.toFloat(), h.toFloat(), p)
    }
    private val en = Place("Rumi Darwaza, Hussainabad Trust Road, Lajpat Nagar, Chowk, Lucknow, Uttar Pradesh 226003, India", "Lucknow", "Lucknow", "Uttar Pradesh", "India", "IN", "226003")
    private val hi = Place("रूमी दरवाज़ा, हुसैनाबाद ट्रस्ट रोड, चौक, लखनऊ, उत्तर प्रदेश 226003, भारत", "लखनऊ", "लखनऊ", "उत्तर प्रदेश", "भारत", "IN", "226003")
    private val base = Record(taken = 1798192860000, lat = 26.860556, lon = 80.915833, acc = 4f, alt = 123.0, bearing = 214f, place = en, temp = "19°C Clear", aqi = "168", work = "hcm", present = "18", centre = "आंगनवाड़ी केंद्र चौक प्रथम", code = "1234", note = "दाल, चावल और सब्ज़ी")

    @Test fun a_templates() = runBlocking {
        val rd = StampRenderer(ctx); val pics = Pictures(ctx, rd); val tiles = Tiles(ctx)
        val sat = tiles.picture(MapStyle.SATELLITE, 17, base.lat!!, base.lon!!); val street = tiles.picture(MapStyle.STREET, 17, base.lat!!, base.lon!!)
        println("maps: satellite=${sat != null} street=${street != null}")
        val sizes = listOf(Triple("portrait", 1080, 1440), Triple("wide", 1440, 1080), Triple("square", 1080, 1080))
        val styles = buildList {
            for (t in Template.entries) add(t.name.lowercase() to StampStyle(t, lang = Lang.EN))
            add("postmark_hindi" to StampStyle(Template.POSTMARK)); add("clock_hindi" to StampStyle(Template.CLOCK)); add("strip_hindi" to StampStyle(Template.STRIP)); add("ticket_hindi" to StampStyle(Template.TICKET))
            add("card_hindi" to StampStyle(Template.CARD, lang = Lang.HI, qr = true)); add("ticket_qr_dms" to StampStyle(Template.TICKET, coord = CoordFmt.DMS, qr = true, mapStyle = MapStyle.STREET))
            add("register_hindi" to StampStyle(Template.REGISTER, lang = Lang.HI, alt = true, aqi = true, plus = true)); add("card_large_top" to StampStyle(Template.CARD, top = true, scale = 1.2f, alt = true, aqi = true, plus = true, map = false))
        }
        for ((n, s) in styles) for ((sn, w, h) in sizes) {
            val r = base.copy(style = s, place = if (s.lang == Lang.HI) hi else en, person = "सुनीता देवी", centre = if (s.lang == Lang.HI) base.centre else "Anganwadi Centre Chowk 1", note = if (s.lang == Lang.HI) base.note else "Rice, dal and vegetables")
            val b = scene(w, h, 0); val c = Canvas(b)
            val box = rd.draw(c, w.toFloat(), h.toFloat(), r, s, Assets(if (s.mapStyle == MapStyle.STREET) street else sat))
            assertTrue("$n/$sn leaves the photo: $box", box.left >= -1 && box.top >= -1 && box.right <= w + 1 && box.bottom <= h + 1)
            assertTrue("$n/$sn covers too much: ${box.height()} of $h", box.height() <= h * .66f)
            if (sn != "square" || n == "card" || n == "register") put(b, "stamp_${n}_$sn")
        }
        // The awkward cases: nothing known, offline, test location, imported.
        for ((n, r) in listOf("nofix" to Record(taken = base.taken), "offline" to base.copy(place = Place()), "mock" to base.copy(mock = true, imported = true, spot = "रूमी दरवाज़ा")))
            for (t in Template.entries) { val b = scene(1080, 1440, 1); rd.draw(Canvas(b), 1080f, 1440f, r, StampStyle(t), Assets()); if (t == Template.CARD || t == Template.POSTMARK) put(b, "edge_${n}_${t.name.lowercase()}") }
        val sheet = Bitmap.createBitmap(1200, 1200, Bitmap.Config.ARGB_8888); val sc = Canvas(sheet)
        Filters.all.forEachIndexed { i, f -> val x = Filters.apply(scene(300, 400, 0), Tune(f.id)); sc.drawBitmap(x, (i % 4) * 300f, (i / 4) * 400f, null); assertNotNull(f) }
        put(sheet, "filters")
        assertNotNull(pics)
    }

    @Test fun b_saveSealExport() = runBlocking {
        val pics = Pictures(ctx, StampRenderer(ctx)); val r = base.copy(spot = "Rumi Darwaza")
        val s = pics.save(scene(1500, 2000, 2), r, Assets(), FolderBy.PLACE_WORK, true)
        val bytes = pics.read(Uri.parse(s.uri))!!
        assertEquals("Phulwari/Uttar Pradesh/Lucknow/Rumi Darwaza/गर्म पका भोजन", s.folder)
        val e = ExifInterface(ByteArrayInputStream(bytes)); val ll = e.latLong!!
        assertEquals(r.lat!!, ll[0], 1e-4); assertEquals(r.lon!!, ll[1], 1e-4); assertEquals(123.0, e.getAltitude(0.0), .5); assertNotNull(e.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals(Seal.State.INTACT, Seal.check(bytes, PhoneKey.public()).state); assertTrue(Seal.check(bytes, PhoneKey.public()).thisPhone)
        val re = pics.jpeg(pics.decode(bytes)!!); assertEquals(Seal.State.NONE, Seal.check(re, PhoneKey.public()).state)
        assertNotNull(pics.cleanFile(s)); assertEquals(1500 to 2000, s.w to s.h)
        val list = listOf(s.copy(id = 1), s.copy(id = 2, note = "=1+1 \"quoted\""), s.copy(id = 3, place = hi, spot = ""))
        val x = Exporter(ctx, pics)
        fun data(k: ExportKind) = ctx.contentResolver.openInputStream(x.run(k, list, "गर्म पका भोजन") {})!!.use { it.readBytes() }
        val pdf = data(ExportKind.PDF); assertEquals("%PDF", String(pdf, 0, 4))
        android.graphics.pdf.PdfRenderer(android.os.ParcelFileDescriptor.open(File(ctx.cacheDir, "t.pdf").apply { writeBytes(pdf) }, android.os.ParcelFileDescriptor.MODE_READ_ONLY)).use { p ->
            assertEquals(2, p.pageCount); p.openPage(0).use { val b = Bitmap.createBitmap(it.width * 2, it.height * 2, Bitmap.Config.ARGB_8888); b.eraseColor(Color.WHITE); it.render(b, null, null, 1); put(b, "report_pdf") } }
        fun names(b: ByteArray) = ZipInputStream(b.inputStream()).use { z -> generateSequence { z.nextEntry }.map { it.name }.toList() }
        val zip = names(data(ExportKind.ZIP)); assertEquals(3, zip.toSet().size); assertTrue(zip.all { it.startsWith("Uttar Pradesh/Lucknow/Rumi Darwaza/") })
        assertEquals(4, names(data(ExportKind.KMZ)).size)
        val csv = String(data(ExportKind.CSV)); assertTrue(csv, csv.contains("\"'=1+1 \"\"quoted\"\"\"")); assertTrue(csv.contains("लखनऊ"))
        val year = 1_798_192_860_000; val many = (0..30).map { s.copy(id = it.toLong(), taken = year - it * 43_200_000L, work = listOf("hcm", "ecce", "open")[it % 3], present = "${10 + it % 5}") }.filter { monthKey(it.taken) == monthKey(year) }
        val table = x.rows(listOf(s.copy(present = "10"), s.copy(present = "20"), s.copy(present = "", work = "open"))); assertEquals(listOf("open" to null, "hcm" to 20), table.map { it.work to it.average }); assertEquals(1, table[1].days)
        val rep = ctx.contentResolver.openInputStream(x.month(many.sortedBy { it.taken }, "आंगनवाड़ी केंद्र चौक प्रथम", "1234", "सुनीता देवी"))!!.use { it.readBytes() }
        android.graphics.pdf.PdfRenderer(android.os.ParcelFileDescriptor.open(File(ctx.cacheDir, "m.pdf").apply { writeBytes(rep) }, android.os.ParcelFileDescriptor.MODE_READ_ONLY)).use { p ->
            for (i in 0..1) p.openPage(i).use { val b = Bitmap.createBitmap(it.width * 2, it.height * 2, Bitmap.Config.ARGB_8888); b.eraseColor(Color.WHITE); it.render(b, null, null, 1); put(b, "month_$i") } }
        pics.delete(s, true); assertFalse(pics.exists(s)); assertNull(pics.cleanFile(s))
    }

    /** Opens every screen of the real app with a filled library, and takes a photo with the emulator's camera. */
    @Test fun c_screens() {
        val pics = Pictures(ctx, StampRenderer(ctx)); val store = Store(ctx); val tiles = Tiles(ctx)
        val places = listOf(
            base.copy(spot = "Rumi Darwaza") to 0, base.copy(taken = base.taken - 4_000_000, style = StampStyle(Template.TICKET), spot = "Rumi Darwaza") to 1,
            base.copy(taken = base.taken - 90_000_000, lat = 26.8467, lon = 80.9462, place = en.copy(address = "Hazratganj, Lucknow, Uttar Pradesh 226001, India"), style = StampStyle(Template.CLOCK), note = "", tune = Tune("dhoop")) to 2,
            base.copy(taken = base.taken - 200_000_000, lat = 27.1751, lon = 78.0421, place = Place("Taj Mahal, Dharmapuri, Agra, Uttar Pradesh 282001, India", "Agra", "Agra", "Uttar Pradesh", "India", "IN", "282001"), style = StampStyle(Template.POSTMARK), work = "visit") to 1,
            base.copy(taken = base.taken - 300_000_000, lat = 18.9220, lon = 72.8347, place = Place("Gateway of India, Apollo Bandar, Colaba, Mumbai, Maharashtra 400001, India", "Mumbai", "Mumbai", "Maharashtra", "India", "IN", "400001"), style = StampStyle(Template.REGISTER), work = "visit") to 0,
            base.copy(taken = base.taken - 400_000_000, lat = 28.6129, lon = 77.2295, place = Place(), style = StampStyle(Template.CARD), work = "") to 2)
        val ids = places.map { (r, i) -> val m = runBlocking { tiles.picture(r.style.mapStyle, r.style.zoom, r.lat!!, r.lon!!) }; store.save(pics.save(scene(1200, 1600, i), r, Assets(m), FolderBy.PLACE_WORK, true)).id }
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            lateinit var vm: AppVm
            sc.onActivity { vm = ViewModelProvider(it)[AppVm::class.java] }
            fun go(f: () -> Unit) = sc.onActivity { f() }
            fun snap(n: String, wait: Long = 2500) { SystemClock.sleep(wait); ins.waitForIdleSync(); put(ins.uiAutomation.takeScreenshot(), "ui_$n") }
            snap("setup", 3000)
            go { vm.set { it.copy(setup = true, centre = "आंगनवाड़ी केंद्र चौक प्रथम", code = "1234", person = "सुनीता देवी", work = "hcm", present = "18") } }
            snap("camera", 14000)
            val before = vm.photos.size
            ins.sendKeyDownUpSync(KeyEvent.KEYCODE_VOLUME_DOWN)
            val end = SystemClock.uptimeMillis() + 40_000; while (vm.photos.size == before && SystemClock.uptimeMillis() < end) SystemClock.sleep(500)
            assertEquals("a photo was taken (${vm.message})", before + 1, vm.photos.size)
            val shot = vm.photos.maxBy { it.id }; println("shot: ${shot.json()}")
            assertTrue(shot.w in 1..4096 && shot.h > shot.w); assertEquals(Seal.State.INTACT, Seal.check(pics.read(Uri.parse(shot.uri))!!, PhoneKey.public()).state)
            put(pics.large(shot, 2000)!!, "taken")
            snap("camera_after", 1500)
            for (t in Template.entries) { go { vm.style { it.copy(template = t) } }; SystemClock.sleep(500) }
            go { vm.open(Screen.Library) }; snap("today")
            go { vm.open(Screen.Photo(ids[0])) }; snap("photo", 4000)
            go { vm.open(Screen.Edit(ids[0])) }; snap("edit", 5000)
            var done = false; go { vm.edit(ids[0], StampStyle(Template.REGISTER), Tune("clear"), "बदली हुई टिप्पणी", "ecce", "22", listOf(Hide(.35f, .5f, .11f))) { done = true } }
            val e2 = SystemClock.uptimeMillis() + 30_000; while (!done && SystemClock.uptimeMillis() < e2) SystemClock.sleep(300)
            assertTrue("edit saved: ${vm.message}", done); assertEquals(before + 1, vm.photos.size)
            go { vm.back(); }; snap("photo_edited", 3000)
            go { while (vm.stack.size > 1) vm.back(); vm.open(Screen.StampEditor) }; snap("stamp_editor", 4000)
            go { vm.back(); vm.open(Screen.Settings) }; snap("settings")
            go { vm.back(); vm.open(Screen.Check) }; snap("check")
            go { vm.back(); vm.fillAddresses() }; val e3 = SystemClock.uptimeMillis() + 40_000; while (vm.pending.isNotEmpty() && SystemClock.uptimeMillis() < e3) SystemClock.sleep(300)
            assertEquals("address added: ${vm.message}", 0, vm.pending.size); println("filled: ${vm.message} " + vm.photos.first { it.id == ids[5] }.folder)
            go { vm.import(listOf(Uri.parse(vm.photos.first { it.id == ids[2] }.uri))) }; val e4 = SystemClock.uptimeMillis() + 40_000; while (vm.photos.size == before + 1 && SystemClock.uptimeMillis() < e4) SystemClock.sleep(300)
            val im = vm.photos.first { it.imported }; assertEquals(26.8467, im.lat!!, 1e-3); assertEquals(base.taken - 90_000_000, im.taken)
            assertEquals("imports are never sealed", Seal.State.NONE, Seal.check(pics.read(Uri.parse(im.uri))!!, PhoneKey.public()).state)
            go { vm.open(Screen.Edit(ids[1])) }; snap("edit_ticket", 5000)
            go { vm.back(); vm.style { it.copy(template = Template.CARD, lang = Lang.EN) }; vm.set { it.copy(hindi = false) } }; snap("camera_english", 9000)
            go { vm.delete(setOf(ids[5], im.id)) }; SystemClock.sleep(1500); assertEquals(before, vm.photos.size)
        }
    }
}
