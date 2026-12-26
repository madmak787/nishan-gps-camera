package me.khanamir.nishan.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import me.khanamir.nishan.R
import me.khanamir.nishan.core.Activities
import me.khanamir.nishan.core.CoordFmt
import me.khanamir.nishan.core.Geo
import me.khanamir.nishan.core.Lang
import me.khanamir.nishan.core.MapStyle
import me.khanamir.nishan.core.Record
import me.khanamir.nishan.core.StampStyle
import me.khanamir.nishan.core.Template
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min

/** Pictures the stamp needs besides text. */
data class Assets(val map: Bitmap? = null, val logo: Bitmap? = null)

/**
 * Draws the stamp. The same code draws the live preview and the final photo, so what is on
 * screen is what is saved. `u` is 1/360 of the photo's short side.
 */
class StampRenderer(ctx: Context) {
    private val body = face(ctx, R.font.mukta_regular)
    private val semi = face(ctx, R.font.mukta_semibold)
    private val bold = face(ctx, R.font.mukta_bold)
    private val num = face(ctx, R.font.rajdhani_semibold)
    private val numB = face(ctx, R.font.rajdhani_bold)
    private fun face(c: Context, id: Int): Typeface = ResourcesCompat.getFont(c, id) ?: Typeface.DEFAULT

    private class Block(val w: Float, val h: Float, val full: Boolean = false, val draw: Canvas.(Float, Float) -> Unit)
    private class Item(val l: StaticLayout, val gap: Float = 0f)

    /** Returns the area the stamp covers. */
    fun draw(c: Canvas, w: Float, h: Float, r: Record, s: StampStyle, a: Assets): RectF {
        var u = min(w, h) / 360f * s.scale
        var b = build(w, r, s, a, u)
        // Long addresses on small or square photos: shrink instead of covering the picture.
        var guard = 0
        while (b.h > h * .62f && guard++ < 8) { u *= .9f; b = build(w, r, s, a, u) }
        val m = if (b.full) 0f else 9 * min(w, h) / 360f
        val x = m
        val y = if (s.top) m else h - b.h - m
        b.draw(c, x, y)
        return RectF(x, y, x + b.w, y + b.h)
    }

    private fun build(w: Float, r: Record, s0: StampStyle, a: Assets, u: Float): Block {
        val s = if (r.hasFix) s0 else s0.copy(map = false) // nothing to show on a map
        val pw = min(w - 18 * u / s.scale, 430 * u)
        return when (s.template) {
            Template.CARD -> card(pw, r, s, a, u)
            Template.TICKET -> ticket(pw, r, s, a, u)
            Template.CLOCK -> clock(pw, r, s, a, u)
            Template.REGISTER -> register(pw, r, s, a, u)
            Template.POSTMARK -> postmark(pw, r, s, a, u)
            Template.STRIP -> strip(w, r, s, a, u)
            Template.MINIMAL -> minimal(pw, r, s, u)
        }
    }

    // ---------- words ----------

    private fun loc(s: StampStyle) = if (s.lang == Lang.HI) Locale("hi", "IN") else Locale.ENGLISH
    private fun fmt(p: String, t: Long, s: StampStyle) = SimpleDateFormat(p, loc(s)).format(Date(t))
    private fun date(r: Record, s: StampStyle) = fmt("EEE, d MMM yyyy", r.taken, s)
    private fun time(r: Record, s: StampStyle) = fmt(if (s.h24) "HH:mm:ss" else "h:mm a", r.taken, s).let { if (s.lang == Lang.EN) it.uppercase(Locale.US) else it }
    private fun zone(r: Record): String {
        val o = TimeZone.getDefault().getOffset(r.taken) / 60000
        return String.format(Locale.US, "GMT%s%02d:%02d", if (o < 0) "-" else "+", Math.abs(o) / 60, Math.abs(o) % 60)
    }
    private val hindi = mapOf(
        "Location not available" to "लोकेशन उपलब्ध नहीं", "Address pending" to "पता बाद में जुड़ेगा",
        "Test location" to "नकली लोकेशन", "Imported photo" to "गैलरी से ली गई फोटो",
        "Present" to "उपस्थित", "Centre" to "केंद्र", "Site" to "स्थान", "Address" to "पता", "Position" to "निर्देशांक", "Date" to "तारीख",
        "Accuracy" to "सटीकता", "Height" to "ऊँचाई", "Facing" to "दिशा", "Weather" to "मौसम", "Taken by" to "फोटो",
        "Remarks" to "टिप्पणी", "Plus code" to "प्लस कोड", "Latitude" to "अक्षांश", "Longitude" to "देशांतर", "Time" to "समय",
        "Photo record" to "फोटो रिकॉर्ड", "Air quality" to "वायु गुणवत्ता",
    )
    private fun t(k: String, s: StampStyle) = if (s.lang == Lang.HI) hindi[k] ?: k else k

    private fun title(r: Record, s: StampStyle): String = if (r.work.isNotBlank()) Activities.name(r.work, s.lang == Lang.HI) else site(r, s)
    /** Second line when the first one names the work. */
    private fun sub(r: Record, s: StampStyle): String = if (r.work.isBlank()) r.centre else if (r.centre.isNotBlank()) centre(r) else site(r, s)
    private fun centre(r: Record) = r.centre + if (r.code.isBlank()) "" else " (${r.code})"
    private fun site(r: Record, s: StampStyle): String {
        val f = Geo.flag(r.place.cc)
        return when {
            r.spot.isNotBlank() -> r.spot
            !r.hasFix -> t("Location not available", s)
            r.place.title.isNotBlank() -> r.place.title + if (f.isEmpty()) "" else "\u00A0$f"
            else -> t("Address pending", s)
        }
    }
    private fun address(r: Record, s: StampStyle): String =
        if (!s.address || !r.hasFix) "" else r.place.address.ifBlank { if (r.spot.isNotBlank() || r.work.isNotBlank()) r.place.title else "" }
    private fun coords(r: Record, s: StampStyle): String =
        if (!s.coords || !r.hasFix) "" else Geo.format(r.lat!!, r.lon!!, s.coord)
    private fun extras(r: Record, s: StampStyle): String = buildList {
        if (s.acc && r.acc != null) add("±${max(1, Math.round(r.acc))} m")
        if (s.bearing && r.bearing != null) add(Geo.compass(r.bearing))
        if (s.alt && r.alt != null) add("${t("Height", s)} ${Math.round(r.alt)} m")
        if (s.weather && r.temp.isNotBlank()) add(r.temp)
        if (s.aqi && r.aqi.isNotBlank()) add("AQI ${r.aqi}")
        if (s.plus && r.hasFix) add(Geo.shortPlus(r.lat!!, r.lon!!))
    }.joinToString("   ")
    private fun remark(r: Record, s: StampStyle) = listOf(if (r.present.isBlank()) "" else "${t("Present", s)}: ${r.present}", r.note, r.person).filter { it.isNotBlank() }.joinToString("  |  ")
    /** Never optional: a test location or an imported picture must say so. */
    private fun warn(r: Record, s: StampStyle) =
        listOfNotNull(if (r.mock) t("Test location", s) else null, if (r.imported) t("Imported photo", s) else null).joinToString("  |  ")

    // ---------- drawing helpers ----------

    private fun lay(
        str: String, size: Float, f: Typeface, color: Int, width: Float, lines: Int = 1,
        shadow: Boolean = false, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL, lead: Float = 1f,
    ): StaticLayout {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = size; typeface = f; this.color = color
            if (shadow) setShadowLayer(size * .22f, 0f, size * .05f, 0xCC000000.toInt())
        }
        return StaticLayout.Builder.obtain(str, 0, str.length, p, max(1, width.toInt()))
            .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false)
            .setLineSpacing(0f, lead).setAlignment(align).build()
    }
    private fun List<Item>.height() = sumOf { (it.l.height + it.gap).toDouble() }.toFloat()
    private fun Canvas.put(l: StaticLayout, x: Float, y: Float) { save(); translate(x, y); l.draw(this); restore() }
    private fun Canvas.stack(items: List<Item>, x: Float, y0: Float) {
        var y = y0
        for (i in items) { y += i.gap; put(i.l, x, y); y += i.l.height }
    }
    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
    private fun alpha(rgb: Int, a: Float) = (rgb and 0xFFFFFF) or ((a * 255).toInt().coerceIn(0, 255) shl 24)

    private fun Canvas.pin(x: Float, y: Float, size: Float, color: Int) {
        val r = size * .36f
        val cy = y - size + r
        val p = Path().apply {
            addCircle(x, cy, r, Path.Direction.CW)
            val t = Path().apply { moveTo(x - r * .9f, cy + r * .42f); lineTo(x, y); lineTo(x + r * .9f, cy + r * .42f); close() }
            op(t, Path.Op.UNION)
        }
        drawOval(RectF(x - r * .6f, y - r * .22f, x + r * .6f, y + r * .22f), fill(0x55000000))
        drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFFFFFFF.toInt(); style = Paint.Style.STROKE; strokeWidth = size * .09f; strokeJoin = Paint.Join.ROUND })
        drawPath(p, fill(color))
        drawCircle(x, cy, r * .42f, fill(0xFFFFFFFF.toInt()))
    }

    private fun Canvas.map(box: RectF, corner: Float, r: Record, s: StampStyle, a: Assets, u: Float) {
        save()
        clipPath(Path().apply { addRoundRect(box, corner, corner, Path.Direction.CW) })
        val m = a.map
        if (m != null) {
            val k = max(box.width() / m.width, box.height() / m.height)
            val sw = box.width() / k; val sh = box.height() / k
            val src = Rect(((m.width - sw) / 2).toInt(), ((m.height - sh) / 2).toInt(), ((m.width + sw) / 2).toInt(), ((m.height + sh) / 2).toInt())
            drawBitmap(m, src, box, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            drawRect(box, fill(0xFF1D3A41.toInt()))
            val g = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40FFFFFF; strokeWidth = .6f * u }
            var i = box.left; while (i < box.right) { drawLine(i, box.top, i, box.bottom, g); i += 14 * u }
            i = box.top; while (i < box.bottom) { drawLine(box.left, i, box.right, i, g); i += 14 * u }
        }
        if (r.hasFix) pin(box.centerX(), box.centerY(), 25 * u, s.accent)
        if (m != null) {
            val credit = lay(if (s.mapStyle == MapStyle.SATELLITE) "Esri, Maxar, Earthstar" else "© OpenStreetMap", 5.4f * u, body, 0xFFFFFFFF.toInt(), box.width() - 6 * u)
            drawRect(box.left, box.bottom - credit.height - 2 * u, box.right, box.bottom, fill(0x73000000))
            put(credit, box.left + 3 * u, box.bottom - credit.height - 1 * u)
        }
        restore()
    }

    private fun Canvas.logo(a: Assets, x: Float, y: Float, w: Float, h: Float, right: Boolean = false) {
        val l = a.logo ?: return
        val k = min(w / l.width, h / l.height)
        val dw = l.width * k; val dh = l.height * k
        val left = if (right) x + w - dw else x
        drawBitmap(l, null, RectF(left, y + (h - dh) / 2, left + dw, y + (h + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private var qrKey = ""; private var qrBmp: Bitmap? = null
    @Synchronized private fun qr(r: Record): Bitmap? {
        if (!r.hasFix) return null
        val link = Geo.mapsLink(r.lat!!, r.lon!!)
        if (link == qrKey) return qrBmp
        val m = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2))
        val px = IntArray(m.width * m.height) { if (m[it % m.width, it / m.width]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        qrBmp = Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888); qrKey = link
        return qrBmp
    }
    private fun Canvas.qr(r: Record, x: Float, y: Float, size: Float) {
        qr(r)?.let { drawBitmap(it, null, RectF(x, y, x + size, y + size), Paint()) }
    }

    private val white = 0xFFFFFFFF.toInt()
    private val soft = 0xFFDCE5E6.toInt()
    private val amber = 0xFFFFC857.toInt()

    // ---------- templates ----------

    private fun card(pw: Float, r: Record, s: StampStyle, a: Assets, u: Float): Block {
        val pad = 9 * u
        val mapW = if (s.map) 96 * u else 0f
        val qrW = if (s.qr && r.hasFix) 58 * u else 0f
        val lg = s.logo && a.logo != null
        val tx = pad + if (s.map) mapW + 10 * u else 3 * u
        val tw = pw - tx - pad - if (qrW > 0) qrW + 8 * u else 0f
        val items = buildList {
            add(Item(lay(title(r, s), 14.4f * u, bold, white, tw - if (lg) 40 * u else 0f, 2, lead = .86f)))
            sub(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 11.6f * u, semi, white, tw, 2, lead = .86f))) }
            address(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10.2f * u, body, soft, tw, 3, lead = .86f), 1 * u)) }
            coords(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 12.6f * u, num, white, tw, 2), 3 * u)) }
            if (s.date) add(Item(lay("${date(r, s)}  ${time(r, s)}  ${zone(r)}", 11.2f * u, semi, white, tw, 2, lead = .86f), 1.5f * u))
            extras(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 11.6f * u, num, soft, tw, 2), 2 * u)) }
            remark(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10.4f * u, semi, soft, tw, 2, lead = .86f), 2 * u)) }
            warn(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10.4f * u, bold, amber, tw), 2 * u)) }
        }
        val inner = max(items.height(), max(if (s.map) 84 * u else 0f, qrW))
        val h = inner + pad * 2
        return Block(pw, h) { x, y ->
            drawRoundRect(RectF(x, y, x + pw, y + h), 13 * u, 13 * u, fill(alpha(0x0C171B, s.opacity)))
            if (s.map) map(RectF(x + pad, y + pad, x + pad + mapW, y + pad + inner), 7 * u, r, s, a, u)
            stack(items, x + tx, y + pad + (inner - items.height()) / 2)
            if (lg) logo(a, x + tx + tw - 36 * u, y + pad, 36 * u, 24 * u, true)
            if (qrW > 0) qr(r, x + pw - pad - qrW, y + pad + (inner - qrW) / 2, qrW)
        }
    }

    private fun ticket(pw: Float, r: Record, s: StampStyle, a: Assets, u: Float): Block {
        val ink = 0xFF16262C.toInt(); val mute = 0xFF55676D.toInt()
        val pad = 11 * u; val stub = 70 * u
        val mapW = if (s.map) 78 * u else 0f
        val tx = mapW + pad
        val tw = pw - stub - tx - pad
        val lab = { k: String -> lay(t(k, s), 8 * u, body, mute, tw / 2) }
        val top = buildList {
            add(Item(lay(title(r, s), 14.5f * u, bold, ink, tw, 2, lead = .86f)))
            sub(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 11 * u, semi, ink, tw, 2, lead = .86f))) }
            address(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 9.4f * u, body, mute, tw, 2, lead = .86f), 1 * u)) }
        }
        val grid = s.coords && r.hasFix
        val la = lab("Latitude"); val lo = lab("Longitude")
        val laV = if (grid) lay(Geo.one(r.lat!!, true, s.coord), 13 * u, num, ink, tw / 2) else null
        val loV = if (grid) lay(Geo.one(r.lon!!, false, s.coord), 13 * u, num, ink, tw / 2) else null
        val foot = buildList {
            // The QR code takes the date's place on the stub, so the date moves here.
            if (s.date && s.qr && r.hasFix) add(Item(lay("${date(r, s)}  ${time(r, s)}", 10.6f * u, semi, ink, tw, 2, lead = .86f), 3 * u))
            extras(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10.6f * u, num, mute, tw, 2), 3 * u)) }
            remark(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 9.6f * u, semi, ink, tw, 2, lead = .86f), 1 * u)) }
            warn(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 9.6f * u, bold, 0xFFB3261E.toInt(), tw), 1 * u)) }
        }
        val gridH = if (grid) 5 * u + la.height + laV!!.height else 0f
        val inner = max(top.height() + gridH + foot.height(), 78 * u)
        val h = inner + pad * 2
        val center = Layout.Alignment.ALIGN_CENTER
        val day = lay(fmt("d", r.taken, s), 34 * u, numB, ink, stub, align = center)
        val mon = lay(fmt("MMM yyyy", r.taken, s), 10.5f * u, semi, ink, stub, align = center)
        val clock = lay(time(r, s), 13 * u, numB, white, stub, align = center)
        return Block(pw, h) { x, y ->
            val cut = 6 * u; val px = x + pw - stub
            val shape = Path().apply {
                addRoundRect(RectF(x, y, x + pw, y + h), 8 * u, 8 * u, Path.Direction.CW)
                op(Path().apply { addCircle(px, y, cut, Path.Direction.CW); addCircle(px, y + h, cut, Path.Direction.CW) }, Path.Op.DIFFERENCE)
            }
            drawPath(shape, fill(alpha(0xF7F8F4, max(.86f, s.opacity))))
            if (s.map) { save(); clipPath(shape); map(RectF(x, y, x + mapW, y + h), 0f, r, s, a, u); restore() }
            drawLine(px, y + cut + 4 * u, px, y + h - cut - 2 * u, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x66445A60; strokeWidth = 1.2f * u; style = Paint.Style.STROKE; pathEffect = DashPathEffect(floatArrayOf(3 * u, 3 * u), 0f) })
            var ty = y + pad + (inner - top.height() - gridH - foot.height()) / 2
            stack(top, x + tx, ty); ty += top.height()
            if (grid) {
                ty += 5 * u
                put(la, x + tx, ty); put(lo, x + tx + tw / 2, ty); ty += la.height
                put(laV!!, x + tx, ty); put(loV!!, x + tx + tw / 2, ty); ty += laV.height
            }
            stack(foot, x + tx, ty)
            if (s.qr && r.hasFix) qr(r, px + 9 * u, y + (h - stub + 18 * u) / 2, stub - 18 * u)
            else if (s.date) {
                val sh = day.height + mon.height + 8 * u + clock.height
                var sy = y + (h - sh) / 2
                put(day, px, sy); sy += day.height; put(mon, px, sy); sy += mon.height + 5 * u
                drawRoundRect(RectF(px + 6 * u, sy - 1 * u, x + pw - 6 * u, sy + clock.height + 2 * u), 4 * u, 4 * u, fill(ink))
                put(clock, px, sy)
            }
        }
    }

    private fun clock(pw: Float, r: Record, s: StampStyle, a: Assets, u: Float): Block {
        val big = lay(fmt(if (s.h24) "HH:mm" else "h:mm", r.taken, s), 58 * u, numB, white, 190 * u, shadow = true)
        val ap = if (s.h24) "" else fmt("a", r.taken, s).uppercase(Locale.US)
        val bw = big.getLineWidth(0)
        val apL = if (ap.isEmpty()) null else lay(ap, 15 * u, numB, white, 40 * u, shadow = true)
        val bar = bw + 9 * u + (apL?.let { it.getLineWidth(0) + 3 * u } ?: 0f)
        val dx = bar + 8 * u
        val dd = lay(fmt("d MMM yyyy", r.taken, s), 15 * u, bold, white, max(40 * u, pw - dx - 4 * u), shadow = true)
        val wd = lay(fmt("EEEE", r.taken, s), 13 * u, semi, white, max(40 * u, pw - dx - 4 * u), shadow = true)
        val items = buildList {
            add(Item(lay(title(r, s), 14.5f * u, bold, white, pw - 6 * u, 2, true, lead = .86f), 1 * u))
            sub(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 11.6f * u, semi, white, pw - 6 * u, 1, true))) }
            address(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10.6f * u, semi, white, pw - 6 * u, 2, true, lead = .86f), 1 * u)) }
            coords(r, s).let { if (it.isNotBlank()) add(Item(lay(listOf(it, extras(r, s)).filter(String::isNotBlank).joinToString("   "), 12.4f * u, num, white, pw - 6 * u, 2, true), 2 * u)) }
            remark(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10.6f * u, semi, white, pw - 6 * u, 2, true), 1 * u)) }
            warn(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10.6f * u, bold, amber, pw - 6 * u, 1, true), 1 * u)) }
        }
        val h = (if (s.date) big.height else 0) + items.height() + 4 * u
        return Block(pw, h) { x0, y ->
            val x = x0 + 4 * u
            var ty = y
            if (s.date) {
                put(big, x, ty)
                val mid = ty + big.height / 2f
                apL?.let { put(it, x + bw + 3 * u, ty + big.getLineBaseline(0) - it.getLineBaseline(0)) }
                drawRoundRect(RectF(x + bar, mid - 17 * u, x + bar + 2.4f * u, mid + 17 * u), u, u, fill(s.accent))
                put(dd, x + dx, mid - dd.height + 1 * u); put(wd, x + dx, mid + 1 * u)
                ty += big.height
            }
            stack(items, x, ty)
            if (s.logo) logo(a, x + pw - 52 * u, y, 44 * u, 34 * u, true)
        }
    }

    private fun register(pw: Float, r: Record, s: StampStyle, a: Assets, u: Float): Block {
        val pad = 9 * u; val lw = 62 * u
        val mapW = if (s.map) 82 * u else 0f
        val tw = pw - pad * 2 - lw - if (s.map) mapW + 8 * u else 0f
        val rows = buildList {
            fun row(k: String, v: String, f: Typeface = semi, lines: Int = 2) {
                if (v.isNotBlank()) add(lay(t(k, s), 9.6f * u, body, 0xFFB9C8CB.toInt(), lw) to lay(v, 10.8f * u, f, white, tw, lines, lead = .86f))
            }
            row("Centre", if (r.centre.isBlank()) "" else centre(r)); row("Present", r.present, num); row("Site", site(r, s)); row("Address", address(r, s), body, 3); row("Position", coords(r, s), num)
            if (s.date) row("Date", "${date(r, s)}, ${time(r, s)}")
            if (s.acc && r.acc != null) row("Accuracy", "±${max(1, Math.round(r.acc))} m", num)
            if (s.bearing && r.bearing != null) row("Facing", Geo.compass(r.bearing), num)
            if (s.alt && r.alt != null) row("Height", "${Math.round(r.alt)} m", num)
            if (s.weather) row("Weather", r.temp)
            if (s.aqi) row("Air quality", if (r.aqi.isBlank()) "" else "AQI ${r.aqi}", num)
            if (s.plus && r.hasFix) row("Plus code", Geo.shortPlus(r.lat!!, r.lon!!), num)
            row("Taken by", r.person); row("Remarks", r.note, body, 3)
        }
        val head = lay(if (r.work.isBlank()) t("Photo record", s) else title(r, s), 14 * u, bold, 0xFF16262C.toInt(), pw - pad * 2 - 60 * u)
        val warning = warn(r, s).let { if (it.isBlank()) null else lay(it, 10.4f * u, bold, amber, pw - pad * 2) }
        val headH = head.height + 8 * u
        val gap = 2.5f * u
        val rowsH = rows.sumOf { (max(it.first.height, it.second.height) + gap).toDouble() }.toFloat()
        val inner = max(rowsH, if (s.map) 74 * u else 0f)
        val h = headH + inner + pad * 1.6f + (warning?.height ?: 0)
        return Block(pw, h) { x, y ->
            save()
            clipPath(Path().apply { addRoundRect(RectF(x, y, x + pw, y + h), 9 * u, 9 * u, Path.Direction.CW) })
            drawRect(x, y, x + pw, y + h, fill(alpha(0x0E2A31, max(.55f, s.opacity))))
            drawRect(x, y, x + pw, y + headH, fill(alpha(0xF7F8F4, .95f)))
            put(head, x + pad, y + 4 * u)
            if (s.logo && a.logo != null) logo(a, x + pw - pad - 54 * u, y + 3 * u, 54 * u, headH - 6 * u, true)
            else pin(x + pw - pad - 8 * u, y + headH - 5 * u, 19 * u, s.accent)
            var ty = y + headH + pad * .8f
            if (s.map) {
                val mx = x + pw - pad - mapW
                if (s.qr && r.hasFix) qr(r, mx, ty, min(mapW, inner)) else map(RectF(mx, ty, mx + mapW, ty + inner - gap), 5 * u, r, s, a, u)
            }
            for ((k, v) in rows) {
                put(k, x + pad, ty + u); put(v, x + pad + lw, ty)
                ty += max(k.height, v.height) + gap
            }
            warning?.let { put(it, x + pad, y + h - it.height - pad * .5f) }
            restore()
        }
    }

    private fun postmark(pw: Float, r: Record, s: StampStyle, a: Assets, u: Float): Block {
        val rad = 55 * u; val d = rad * 2
        val tw = pw - d - 14 * u
        val items = buildList {
            add(Item(lay(title(r, s), 15 * u, bold, white, tw, 2, true, lead = .86f)))
            sub(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 11.4f * u, semi, white, tw, 2, true, lead = .86f))) }
            address(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10 * u, semi, white, tw, 2, true, lead = .86f), 1 * u)) }
            coords(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 12 * u, num, white, tw, 2, true), 2 * u)) }
            extras(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 11.4f * u, num, white, tw, 2, true), 1 * u)) }
            remark(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10.2f * u, semi, white, tw, 1, true), 1 * u)) }
            warn(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10.2f * u, bold, amber, tw, 1, true), 1 * u)) }
        }
        val h = max(d, items.height())
        val c = Layout.Alignment.ALIGN_CENTER
        val day = lay(fmt("d MMM", r.taken, s).uppercase(loc(s)), 20 * u, numB, white, d, shadow = true, align = c)
        val yr = lay(fmt("yyyy", r.taken, s), 13 * u, num, white, d, shadow = true, align = c)
        val tm = lay(time(r, s), 11.5f * u, num, white, d, shadow = true, align = c)
        return Block(pw, h) { x, y ->
            stack(items, x + 2 * u, y + h - items.height())
            val cx = x + pw - rad - 2 * u; val cy = y + h - rad
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white; style = Paint.Style.STROKE; strokeWidth = 1.8f * u; setShadowLayer(3 * u, 0f, 0f, 0x99000000.toInt()) }
            drawCircle(cx, cy, rad - 3 * u, fill(alpha(0x0C171B, s.opacity * .45f)))
            drawCircle(cx, cy, rad - 3 * u, ring); ring.strokeWidth = u; drawCircle(cx, cy, rad - 19 * u, ring)
            val arcR = rad - 14.5f * u
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white; typeface = semi; textSize = 9.6f * u; textAlign = Paint.Align.CENTER }
            fun arc(str: String, start: Float, sweep: Float, off: Float) {
                if (str.isBlank()) return
                val p = Path().apply { addArc(RectF(cx - arcR, cy - arcR, cx + arcR, cy + arcR), start, sweep) }
                val room = Math.PI.toFloat() * arcR * .92f
                var z = str; while (z.length > 3 && tp.measureText(z) > room) z = z.dropLast(1)
                drawTextOnPath(z.trim(), p, 0f, off, tp)
            }
            arc(r.place.area.ifBlank { r.place.city }.uppercase(loc(s)), 180f, 180f, 0f)
            arc(listOf(r.place.state, r.place.pin).filter { it.isNotBlank() }.joinToString(" ").uppercase(loc(s)), 180f, -180f, 6.4f * u)
            var ty = cy - (day.height + yr.height + tm.height) / 2f
            put(day, cx - rad, ty); ty += day.height; put(yr, cx - rad, ty); ty += yr.height; put(tm, cx - rad, ty)
        }
    }

    private fun strip(w: Float, r: Record, s: StampStyle, a: Assets, u: Float): Block {
        val pad = 11 * u; val iw = w - pad * 2 - 20 * u
        val right = Layout.Alignment.ALIGN_OPPOSITE
        val dt = if (s.date) lay("${fmt("d MMM yyyy", r.taken, s)}  ${time(r, s)}", 11 * u, semi, white, iw * .46f, 1, align = right) else null
        val ti = lay(title(r, s), 12.4f * u, bold, white, iw - if (dt == null) 0f else dt.getLineWidth(0) + 8 * u)
        val line = listOf(coords(r, s), extras(r, s)).filter { it.isNotBlank() }.joinToString("   ")
        val items = buildList {
            sub(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10.4f * u, semi, white, iw))) }
            address(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 9.6f * u, body, soft, iw, 1), 0f)) }
            if (line.isNotBlank()) add(Item(lay(line, 11.4f * u, num, white, iw, 2), 1 * u))
            remark(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 9.8f * u, semi, soft, iw), 1 * u)) }
            warn(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 9.8f * u, bold, amber, iw), 1 * u)) }
        }
        val h = pad * 1.5f + ti.height + items.height()
        return Block(w, h, full = true) { x, y ->
            drawRect(x, y, x + w, y + h, fill(alpha(0x0C171B, s.opacity)))
            pin(x + pad + 6 * u, y + pad * .75f + 17 * u, 18 * u, s.accent)
            val tx = x + pad + 20 * u
            put(ti, tx, y + pad * .75f)
            dt?.let { put(it, tx + iw - it.width, y + pad * .75f + 1 * u) }
            stack(items, tx, y + pad * .75f + ti.height)
        }
    }

    private fun minimal(pw: Float, r: Record, s: StampStyle, u: Float): Block {
        val items = buildList {
            coords(r, s).let { add(Item(lay(it.ifBlank { title(r, s) }, 16 * u, numB, white, pw, 2, true))) }
            val second = listOf(if (r.work.isNotBlank()) title(r, s) else "", if (r.spot.isNotBlank()) r.spot else r.place.area, if (s.date) "${fmt("d MMM yyyy", r.taken, s)}, ${time(r, s)}" else "")
                .filter { it.isNotBlank() }.joinToString("   ")
            if (second.isNotBlank()) add(Item(lay(second, 11 * u, semi, white, pw, 2, true), 0f))
            warn(r, s).let { if (it.isNotBlank()) add(Item(lay(it, 10.4f * u, bold, amber, pw, 1, true), 1 * u)) }
        }
        return Block(pw, items.height()) { x, y -> stack(items, x + 3 * u, y) }
    }
}
