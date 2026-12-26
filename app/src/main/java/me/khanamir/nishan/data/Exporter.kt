package me.khanamir.nishan.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.MediaStore
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import me.khanamir.nishan.R
import me.khanamir.nishan.core.Activities
import me.khanamir.nishan.core.CoordFmt
import me.khanamir.nishan.core.Geo
import me.khanamir.nishan.core.Record
import me.khanamir.nishan.core.Words
import me.khanamir.nishan.core.photosWord
import me.khanamir.nishan.core.tr
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.min

enum class ExportKind(val label: String, val about: String, val ext: String, val mime: String) {
    PDF("PDF report", "Two photos a page with address, position and notes", "pdf", "application/pdf"),
    ZIP("ZIP of photos", "Photos in folders by place", "zip", "application/zip"),
    KMZ("Google Earth map", "Every photo pinned where it was taken (KMZ)", "kmz", "application/vnd.google-earth.kmz"),
    CSV("Excel sheet", "One row a photo with all details (CSV)", "csv", "text/csv"),
}

class Exporter(private val ctx: Context, private val pics: Pictures) {
    private val df get() = SimpleDateFormat("d MMM yyyy, h:mm a", Words.locale)
    private fun work(r: Record) = if (r.work.isBlank()) "" else Activities.name(r.work, Words.hi)

    /** Writes to Download/Phulwari and returns the file. */
    fun run(kind: ExportKind, list: List<Record>, title: String, step: (Int) -> Unit): Uri =
        write("Phulwari_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + "." + kind.ext, kind.mime) { o ->
            when (kind) {
                ExportKind.PDF -> pdf(o, list, title, step); ExportKind.ZIP -> zip(o, list, step)
                ExportKind.KMZ -> kmz(o, list, title, step); ExportKind.CSV -> csv(o, list)
            }
        }

    private fun write(name: String, mime: String, body: (OutputStream) -> Unit): Uri {
        val cr = ctx.contentResolver
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/Phulwari"); put(MediaStore.Downloads.IS_PENDING, 1)
        }) ?: error("Could not create the file")
        try {
            (cr.openOutputStream(uri) ?: error("Could not write the file")).buffered().use(body)
            cr.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            return uri
        } catch (e: Exception) { runCatching { cr.delete(uri, null, null) }; throw e }
    }

    /** One row of the month table. */
    data class Row(val work: String, val days: Int, val photos: Int, val average: Int?)

    /** Average counts each day once, using that day's largest number. */
    fun rows(list: List<Record>): List<Row> {
        val day = SimpleDateFormat("yyyyMMdd", Locale.US)
        return list.groupBy { it.work }.map { (w, rs) ->
            val days = rs.groupBy { day.format(Date(it.taken)) }
            val n = days.values.mapNotNull { d -> d.mapNotNull { it.present.toIntOrNull() }.maxOrNull() }
            Row(w, days.size, rs.size, if (n.isEmpty()) null else Math.round(n.average()).toInt())
        }.sortedBy { r -> Activities.all.indexOfFirst { it.id == r.work }.let { if (it < 0) 99 else it } }
    }

    /** Summary page, then nine photos a page: one of each work a day, the latest taken. */
    fun month(list: List<Record>, centre: String, code: String, person: String): Uri =
        write("Phulwari_" + SimpleDateFormat("yyyy-MM", Locale.US).format(Date(list[0].taken)) + ".pdf", "application/pdf") { o -> monthPdf(o, list, centre, code, person) }

    private fun monthPdf(o: OutputStream, list: List<Record>, centre: String, code: String, person: String) {
        val m = 36f; val w = 595; val h = 842
        val reg = ResourcesCompat.getFont(ctx, R.font.mukta_regular) ?: Typeface.DEFAULT
        val bold = ResourcesCompat.getFont(ctx, R.font.mukta_bold) ?: Typeface.DEFAULT_BOLD
        val ink = 0xFF16262C.toInt(); val mute = 0xFF55676D.toInt()
        val day = SimpleDateFormat("yyyyMMdd", Locale.US)
        val shown = list.groupBy { day.format(Date(it.taken)) + it.work }.map { it.value.last() }.sortedBy { it.taken }.take(180)
        val pages = 1 + (shown.size + 8) / 9
        val doc = PdfDocument()
        try {
            fun lay(s: String, sz: Float, f: Typeface, c: Int, width: Float, n: Int = 1, right: Boolean = false) =
                StaticLayout.Builder.obtain(s, 0, s.length, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sz; typeface = f; color = c }, width.toInt()).setMaxLines(n)
                    .setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).setAlignment(if (right) android.text.Layout.Alignment.ALIGN_OPPOSITE else android.text.Layout.Alignment.ALIGN_NORMAL).build()
            fun android.graphics.Canvas.put(l: StaticLayout, x: Float, y: Float) { save(); translate(x, y); l.draw(this); restore() }
            fun page(n: Int, body: (android.graphics.Canvas) -> Unit) {
                val p = doc.startPage(PdfDocument.PageInfo.Builder(w, h, n).create()); body(p.canvas)
                p.canvas.put(lay("${tr("Page")} $n / $pages", 9f, reg, mute, 100f, right = true), w - m - 100, h - 30f); doc.finishPage(p)
            }
            val title = tr("Month report") + ": " + Words.date("MMMM yyyy", list[0].taken)
            page(1) { c ->
                var y = m
                fun line(s: String, sz: Float, f: Typeface, col: Int, gap: Float) { if (s.isBlank()) return; val l = lay(s, sz, f, col, w - 2 * m, 2); c.put(l, m, y); y += l.height + gap }
                line(title, 21f, bold, ink, 8f)
                line(centre + if (code.isBlank()) "" else " ($code)", 14f, bold, ink, 2f); line(person, 12f, reg, ink, 2f)
                line(list.map { it.place.title }.firstOrNull { it.isNotBlank() } ?: "", 12f, reg, mute, 18f)
                val x = floatArrayOf(m, 330f, 400f, 470f); val cw = floatArrayOf(285f, 60f, 60f, w - m - 470f)
                fun row(a: List<String>, f: Typeface, col: Int) {
                    val ls = a.mapIndexed { i, s -> lay(s, 11.5f, f, col, cw[i], 2, i > 0) }
                    ls.forEachIndexed { i, l -> c.put(l, x[i], y) }; y += ls.maxOf { it.height } + 6
                    c.drawLine(m, y, w - m, y, Paint().apply { color = 0xFFCBD7D5.toInt(); strokeWidth = .7f }); y += 6
                }
                row(listOf(tr("Work"), tr("Days"), tr("Photos"), tr("Average present")), bold, mute)
                for (r in rows(list)) row(listOf(if (r.work.isBlank()) tr("Photo") else Activities.name(r.work, Words.hi), "${r.days}", "${r.photos}", r.average?.toString() ?: ""), reg, ink)
                row(listOf(tr("Total"), "${list.map { day.format(Date(it.taken)) }.distinct().size}", "${list.size}", ""), bold, ink)
                y += 8
                if (shown.size < list.size) line(if (Words.hi) "आगे ${list.size} में से ${shown.size} फोटो दी गई हैं।" else "The next pages show ${shown.size} of ${photosWord(list.size)}.", 10.5f, reg, mute, 4f)
                line(tr("Photo record made with the Phulwari app from the photos on this phone. It is not a government record."), 10.5f, reg, mute, 0f)
            }
            shown.chunked(9).forEachIndexed { p, nine -> page(p + 2) { c ->
                c.put(lay(title, 11f, bold, ink, w - 2 * m), m, 22f)
                nine.forEachIndexed { i, r ->
                    val cw = (w - 2 * m - 20) / 3; val x = m + i % 3 * (cw + 10); val y = 46f + i / 3 * 255f; val ph = 205f
                    pics.large(r, 620)?.let { b ->
                        val s = min(cw / b.width, ph / b.height)
                        c.drawBitmap(b, null, RectF(x, y + ph - b.height * s, x + b.width * s, y + ph), Paint(Paint.FILTER_BITMAP_FLAG))
                    }
                    c.put(lay(work(r).ifBlank { r.spot.ifBlank { r.place.area } }, 9.5f, bold, ink, cw), x, y + ph + 4)
                    c.put(lay(df.format(Date(r.taken)) + if (r.present.isBlank()) "" else "  ${tr("Present")}: ${r.present}", 8.5f, reg, mute, cw), x, y + ph + 18)
                }
            } }
            doc.writeTo(o)
        } finally { doc.close() }
    }

    private fun csv(o: OutputStream, list: List<Record>) {
        // A leading apostrophe stops Excel running a note such as "=1+1" as a formula.
        fun q(s: String) = "\"" + (if (s.isNotEmpty() && s[0] in "=+-@") "'$s" else s).replace("\"", "\"\"") + "\""
        fun n(v: Double?, f: String) = if (v == null) "" else String.format(Locale.US, f, v)
        val iso = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        o.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        val sb = StringBuilder("File,Taken,Time source,Place,Address,Area,State,PIN,Latitude,Longitude,Accuracy m,Height m,Facing deg,Plus code,Weather,Work,Present,Centre,Centre code,Note,Taken by,Test location,Imported,Map link\r\n")
        for (r in list) sb.append(listOf(q(r.name), iso.format(Date(r.taken)), q(r.timeSource.label), q(r.spot), q(r.place.address), q(r.place.area), q(r.place.state),
            q(r.place.pin), n(r.lat, "%.6f"), n(r.lon, "%.6f"), n(r.acc?.toDouble(), "%.0f"), n(r.alt, "%.0f"), n(r.bearing?.toDouble(), "%.0f"),
            if (r.hasFix) q(Geo.plusCode(r.lat!!, r.lon!!)) else "", q(r.temp), q(work(r)), q(r.present), q(r.centre), q(r.code), q(r.note), q(r.person),
            if (r.mock) "Yes" else "No", if (r.imported) "Yes" else "No", if (r.hasFix) q(Geo.mapsLink(r.lat!!, r.lon!!)) else "").joinToString(",")).append("\r\n")
        o.write(sb.toString().toByteArray())
    }

    private fun zip(o: OutputStream, list: List<Record>, step: (Int) -> Unit) {
        val z = ZipOutputStream(o); z.setLevel(0)
        val used = HashSet<String>()
        list.forEachIndexed { i, r ->
            pics.read(Uri.parse(r.uri))?.let {
                val base = r.folder.removePrefix("Phulwari/").ifBlank { "Photos" } + "/" + r.name.removeSuffix(".jpg")
                var n = "$base.jpg"; var k = 2
                while (!used.add(n)) n = "${base}_${k++}.jpg"
                z.putNextEntry(ZipEntry(n).apply { time = r.taken }); z.write(it); z.closeEntry()
            }
            step(i + 1)
        }
        z.finish()
    }

    private fun xml(s: String) = s.filter { it >= ' ' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun kmz(o: OutputStream, list: List<Record>, title: String, step: (Int) -> Unit) {
        val z = ZipOutputStream(o)
        val on = list.filter { it.hasFix }
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document><name>${xml(title)}</name>\n")
        for ((area, rs) in on.groupBy { it.spot.ifBlank { it.place.area.ifBlank { "Other" } } }) {
            sb.append("<Folder><name>${xml(area)}</name>\n")
            for (r in rs) sb.append("<Placemark><name>${xml(df.format(Date(r.taken)))}</name><description>${xml("<img src=\"files/${r.id}.jpg\" width=\"420\"/><br/>${xml(r.place.address)}<br/>${xml(r.note)}")}</description>")
                .append(String.format(Locale.US, "<Point><coordinates>%.6f,%.6f</coordinates></Point></Placemark>\n", r.lon, r.lat))
            sb.append("</Folder>\n")
        }
        sb.append("</Document></kml>")
        z.putNextEntry(ZipEntry("doc.kml")); z.write(sb.toString().toByteArray()); z.closeEntry()
        on.forEachIndexed { i, r ->
            pics.large(r, 1280)?.let { b -> z.putNextEntry(ZipEntry("files/${r.id}.jpg")); z.write(pics.jpeg(b, 82)); z.closeEntry(); b.recycle() }
            step(i + 1)
        }
        z.finish()
    }

    private fun pdf(o: OutputStream, list: List<Record>, title: String, step: (Int) -> Unit) {
        val W = 595; val H = 842; val m = 34f
        val reg = ResourcesCompat.getFont(ctx, R.font.mukta_regular) ?: Typeface.DEFAULT
        val bold = ResourcesCompat.getFont(ctx, R.font.mukta_bold) ?: Typeface.DEFAULT_BOLD
        fun tp(sz: Float, f: Typeface, c: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sz; typeface = f; color = c }
        fun lay(s: String, p: TextPaint, w: Float, n: Int) = StaticLayout.Builder.obtain(s, 0, s.length, p, w.toInt()).setMaxLines(n).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
        val ink = 0xFF16262C.toInt(); val mute = 0xFF55676D.toInt()
        val doc = PdfDocument()
        try {
            val pages = (list.size + 1) / 2
            for (p in 0 until pages) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, p + 1).create()); val c = page.canvas
                c.save(); c.translate(m, 26f)
                lay(title, tp(16f, bold, ink), W - 2 * m - 90, 1).draw(c); c.restore()
                c.drawText("${tr("Page")} ${p + 1} / $pages", W - m, 42f, tp(9f, reg, mute).apply { textAlign = Paint.Align.RIGHT })
                c.drawLine(m, 54f, W - m, 54f, Paint().apply { color = ink; strokeWidth = 1f })
                for (k in 0..1) {
                    val i = p * 2 + k; if (i >= list.size) break
                    val r = list[i]; val top = 66f + k * 380f
                    val boxW = 300f; val boxH = 360f
                    // About 200 dpi in print. Text still sits at the true size of the picture box.
                    pics.large(r, 1100)?.let { b ->
                        val s = min(boxW / b.width, boxH / b.height)
                        c.drawBitmap(b, null, RectF(m, top, m + b.width * s, top + b.height * s), Paint(Paint.FILTER_BITMAP_FLAG))
                    }
                    var y = top; val x = m + boxW + 16; val w = W - m - x
                    fun line(label: String, v: String, n: Int = 4) {
                        if (v.isBlank() || y > top + 335) return // never run into the photo below
                        val a = lay(label, tp(8.5f, reg, mute), w, 1); val b = lay(v, tp(10.5f, reg, ink), w, n)
                        c.save(); c.translate(x, y); a.draw(c); c.translate(0f, a.height.toFloat()); b.draw(c); c.restore()
                        y += a.height + b.height + 7
                    }
                    val head = lay("${i + 1}. " + work(r).ifBlank { r.spot.ifBlank { r.place.area.ifBlank { tr("Photo") } } }, tp(13f, bold, ink), w, 2)
                    c.save(); c.translate(x, y); head.draw(c); c.restore(); y += head.height + 8
                    line(tr("Centre"), listOf(r.centre, r.code).filter { it.isNotBlank() }.joinToString(", ")); line(tr("Present"), r.present)
                    line(tr("Address"), r.place.address); if (r.hasFix) line(tr("Position"), Geo.format(r.lat!!, r.lon!!, CoordFmt.DECIMAL))
                    line(tr("Taken"), "${df.format(Date(r.taken))}  (${tr(r.timeSource.label)})")
                    r.acc?.let { line(tr("Accuracy"), "±${it.toInt().coerceAtLeast(1)} m") }
                    line(tr("Weather"), r.temp); line(tr("Note"), r.note, 6); line(tr("Taken by"), r.person)
                    if (r.mock) line(tr("Warning"), tr("The phone was using a test (mock) location")); if (r.imported) line(tr("Warning"), tr("Imported photo, not taken in this app"))
                }
                doc.finishPage(page); step(min(list.size, (p + 1) * 2))
            }
            doc.writeTo(o)
        } finally { doc.close() }
    }
}
