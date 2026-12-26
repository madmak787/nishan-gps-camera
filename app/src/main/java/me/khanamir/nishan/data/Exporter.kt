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
import me.khanamir.nishan.core.CoordFmt
import me.khanamir.nishan.core.Geo
import me.khanamir.nishan.core.Record
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.min

enum class ExportKind(val label: String, val about: String, val ext: String, val mime: String) {
    PDF("PDF report", "Two photos a page with address, position and notes", "pdf", "application/pdf"),
    ZIP("ZIP of photos", "Full-size photos in folders by place", "zip", "application/zip"),
    KMZ("Google Earth map", "Every photo pinned where it was taken (KMZ)", "kmz", "application/vnd.google-earth.kmz"),
    CSV("Excel sheet", "One row a photo with all details (CSV)", "csv", "text/csv"),
}

class Exporter(private val ctx: Context, private val pics: Pictures) {
    private val df = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH)

    /** Writes to Download/Nishan and returns the file. */
    fun run(kind: ExportKind, list: List<Record>, title: String, step: (Int) -> Unit): Uri {
        val cr = ctx.contentResolver
        val name = "Nishan_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + "." + kind.ext
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, kind.mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/Nishan"); put(MediaStore.Downloads.IS_PENDING, 1)
        }) ?: error("Could not create the file")
        try {
            (cr.openOutputStream(uri) ?: error("Could not write the file")).buffered().use { o ->
                when (kind) {
                    ExportKind.PDF -> pdf(o, list, title, step); ExportKind.ZIP -> zip(o, list, step)
                    ExportKind.KMZ -> kmz(o, list, title, step); ExportKind.CSV -> csv(o, list)
                }
            }
            cr.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            return uri
        } catch (e: Exception) { runCatching { cr.delete(uri, null, null) }; throw e }
    }

    private fun csv(o: OutputStream, list: List<Record>) {
        // A leading apostrophe stops Excel running a note such as "=1+1" as a formula.
        fun q(s: String) = "\"" + (if (s.isNotEmpty() && s[0] in "=+-@") "'$s" else s).replace("\"", "\"\"") + "\""
        fun n(v: Double?, f: String) = if (v == null) "" else String.format(Locale.US, f, v)
        val iso = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        o.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        val sb = StringBuilder("File,Taken,Time source,Place,Address,Area,State,PIN,Latitude,Longitude,Accuracy m,Height m,Facing deg,Plus code,Weather,Project,Note,Taken by,Test location,Imported,Map link\r\n")
        for (r in list) sb.append(listOf(q(r.name), iso.format(Date(r.taken)), q(r.timeSource.label), q(r.spot), q(r.place.address), q(r.place.area), q(r.place.state),
            q(r.place.pin), n(r.lat, "%.6f"), n(r.lon, "%.6f"), n(r.acc?.toDouble(), "%.0f"), n(r.alt, "%.0f"), n(r.bearing?.toDouble(), "%.0f"),
            if (r.hasFix) q(Geo.plusCode(r.lat!!, r.lon!!)) else "", q(r.temp), q(r.project), q(r.note), q(r.person),
            if (r.mock) "Yes" else "No", if (r.imported) "Yes" else "No", if (r.hasFix) q(Geo.mapsLink(r.lat!!, r.lon!!)) else "").joinToString(",")).append("\r\n")
        o.write(sb.toString().toByteArray())
    }

    private fun zip(o: OutputStream, list: List<Record>, step: (Int) -> Unit) {
        val z = ZipOutputStream(o); z.setLevel(0)
        val used = HashSet<String>()
        list.forEachIndexed { i, r ->
            pics.read(Uri.parse(r.uri))?.let {
                val base = r.folder.removePrefix("Nishan/").ifBlank { "Photos" } + "/" + r.name.removeSuffix(".jpg")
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
                c.drawText("Page ${p + 1} of $pages", W - m, 42f, tp(9f, reg, mute).apply { textAlign = Paint.Align.RIGHT })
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
                        if (v.isBlank()) return
                        val a = lay(label, tp(8.5f, reg, mute), w, 1); val b = lay(v, tp(10.5f, reg, ink), w, n)
                        c.save(); c.translate(x, y); a.draw(c); c.translate(0f, a.height.toFloat()); b.draw(c); c.restore()
                        y += a.height + b.height + 7
                    }
                    val head = lay("${i + 1}. " + r.spot.ifBlank { r.place.area.ifBlank { "Photo" } }, tp(13f, bold, ink), w, 2)
                    c.save(); c.translate(x, y); head.draw(c); c.restore(); y += head.height + 8
                    line("Address", r.place.address); if (r.hasFix) line("Position", Geo.format(r.lat!!, r.lon!!, CoordFmt.DECIMAL))
                    line("Taken", "${df.format(Date(r.taken))}  (${r.timeSource.label.lowercase()})")
                    r.acc?.let { line("Accuracy", "±${it.toInt().coerceAtLeast(1)} m") }
                    line("Weather", r.temp); line("Project", r.project); line("Note", r.note, 6); line("Taken by", r.person)
                    if (r.mock) line("Warning", "The phone was using a test (mock) location"); if (r.imported) line("Warning", "Imported photo, not taken in Nishan")
                }
                doc.finishPage(page); step(min(list.size, (p + 1) * 2))
            }
            doc.writeTo(o)
        } finally { doc.close() }
    }
}
