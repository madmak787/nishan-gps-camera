package me.khanamir.nishan.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Vaccines
import androidx.compose.material.icons.rounded.Yard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.khanamir.nishan.AppVm
import me.khanamir.nishan.core.Activities
import me.khanamir.nishan.core.Geo
import me.khanamir.nishan.core.Words
import me.khanamir.nishan.core.MapStyle
import me.khanamir.nishan.core.Record
import me.khanamir.nishan.core.StampStyle
import me.khanamir.nishan.core.Template
import me.khanamir.nishan.core.tr
import me.khanamir.nishan.render.Assets
import me.khanamir.nishan.render.Filters
import me.khanamir.nishan.render.StampRenderer
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private val thumbs = object : LruCache<String, Bitmap>(40 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount / 1024 }

@Composable fun Thumb(vm: AppVm, r: Record, modifier: Modifier = Modifier, px: Int = 360) {
    val key = "${r.uri}|$px"
    val b by produceState(thumbs.get(key), key) {
        if (value == null) value = withContext(Dispatchers.IO) { vm.pics.thumb(r, px) }?.also { thumbs.put(key, it) }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        b?.let { Image(it.asImageBitmap(), workName(r).ifBlank { placeName(r) }, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

fun workName(r: Record): String = if (r.work.isBlank()) "" else Activities.name(r.work, Words.hi)

fun workIcon(id: String): ImageVector = when (id) {
    "open" -> Icons.Rounded.MeetingRoom; "ecce" -> Icons.Rounded.School; "hcm" -> Icons.Rounded.Restaurant; "thr" -> Icons.Rounded.ShoppingBag
    "growth" -> Icons.Rounded.MonitorWeight; "visit" -> Icons.Rounded.Home; "health" -> Icons.Rounded.Vaccines; "event" -> Icons.Rounded.Celebration
    "clean" -> Icons.Rounded.CleaningServices; "garden" -> Icons.Rounded.Yard; "meeting" -> Icons.Rounded.Groups; else -> Icons.Rounded.MoreHoriz
}

fun placeName(r: Record): String = when {
    r.spot.isNotBlank() -> r.spot
    r.place.area.isNotBlank() -> r.place.area
    r.place.city.isNotBlank() -> r.place.city
    r.hasFix -> tr("Address pending")
    else -> tr("No location")
}

/** Draws a stamp as it would look on a photo `virtualW` pixels wide, scaled into this space. */
fun DrawScope.stampAt(rd: StampRenderer, r: Record, s: StampStyle, a: Assets, photoAspect: Float) {
    val vw = 1080f; val vh = vw / photoAspect
    val k = size.width / vw
    drawIntoCanvas {
        val c = it.nativeCanvas
        c.save(); c.scale(k, k)
        c.translate(0f, if (s.top) 0f else size.height / k - vh)
        rd.draw(c, vw, vh, r, s, a)
        c.restore()
    }
}

@Composable fun TemplateRow(vm: AppVm, r: Record, style: StampStyle, a: Assets, pad: PaddingValues, onDark: Boolean, pick: (Template) -> Unit) {
    val st = rememberLazyListState(max(0, style.template.ordinal - 1))
    LazyRow(state = st, contentPadding = pad, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(Template.entries) { t ->
            val on = t == style.template
            val ring = if (onDark) Cam.orange else MaterialTheme.colorScheme.secondary
            Column(Modifier.width(148.dp).clip(RoundedCornerShape(10.dp)).clickable { pick(t) }.semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(148.dp, 92.dp).clip(RoundedCornerShape(10.dp)).background(scene).border(if (on) 2.5.dp else 0.dp, if (on) ring else Color.Transparent, RoundedCornerShape(10.dp)).padding(3.dp)) {
                    stampAt(vm.renderer, r, style.copy(template = t, top = false, scale = 1.08f), a, .75f)
                }
                Text(tr(t.label), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, color = if (on) ring else if (onDark) Cam.dim else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
val scene = Brush.verticalGradient(listOf(Color(0xFF8FB3BC), Color(0xFFA9B9A2), Color(0xFF5F6F58)))

@Composable fun FilterRow(sample: Bitmap?, value: String, pad: PaddingValues, onDark: Boolean, pick: (String) -> Unit) {
    val st = rememberLazyListState(max(0, Filters.all.indexOfFirst { it.id == value } - 1))
    val img = remember(sample) { sample?.asImageBitmap() }
    LazyRow(state = st, contentPadding = pad, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(Filters.all) { f ->
            val on = f.id == value
            val ring = if (onDark) Cam.orange else MaterialTheme.colorScheme.secondary
            val cf = remember(f.id) { ColorFilter.colorMatrix(ColorMatrix(Filters.matrix(me.khanamir.nishan.core.Tune(f.id)).array)) }
            Column(Modifier.width(74.dp).clip(RoundedCornerShape(10.dp)).clickable { pick(f.id) }.semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
                val m = Modifier.size(74.dp).clip(RoundedCornerShape(10.dp)).border(if (on) 2.5.dp else 0.dp, if (on) ring else Color.Transparent, RoundedCornerShape(10.dp))
                if (img != null) Image(img, null, m, contentScale = ContentScale.Crop, colorFilter = cf)
                else Canvas(m) { drawSample(cf) }
                Text(tr(f.label), Modifier.padding(top = 4.dp), maxLines = 1, style = MaterialTheme.typography.labelMedium, color = if (on) ring else if (onDark) Cam.dim else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
/** A small landscape for judging filters before any photo exists. */
private fun DrawScope.drawSample(cf: ColorFilter) {
    drawRect(Color(0xFF7FB6D9), colorFilter = cf)
    drawCircle(Color(0xFFFFD27A), size.width * .13f, Offset(size.width * .72f, size.height * .27f), colorFilter = cf)
    drawOval(Color(0xFF6E9B57), Offset(-size.width * .3f, size.height * .5f), androidx.compose.ui.geometry.Size(size.width * 1.2f, size.height * .9f), colorFilter = cf)
    drawOval(Color(0xFFB5653A), Offset(size.width * .3f, size.height * .66f), androidx.compose.ui.geometry.Size(size.width * 1.1f, size.height * .8f), colorFilter = cf)
}

// ---------- map ----------

private const val TILE = 256.0

@Composable fun SlippyMap(vm: AppVm, list: List<Record>, style: MapStyle, modifier: Modifier = Modifier, onOpen: (List<Record>) -> Unit) {
    val pts = remember(list) { list.filter { it.hasFix } }
    var zoom by remember { mutableDoubleStateOf(4.0) }
    var cx by remember { mutableDoubleStateOf(Geo.tileX(80.0, 0.0)) } // 0..1 world units
    var cy by remember { mutableDoubleStateOf(Geo.tileY(23.0, 0.0)) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var tick by remember { mutableIntStateOf(0) }
    var fitted by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val scale = max(1.0, density / 1.6) // tiles drawn larger on dense screens so labels stay readable

    LaunchedEffect(pts, size) {
        if (fitted || pts.isEmpty() || size == IntSize.Zero) return@LaunchedEffect
        val xs = pts.map { Geo.tileX(it.lon!!, 0.0) }; val ys = pts.map { Geo.tileY(it.lat!!, 0.0) }
        cx = (xs.min() + xs.max()) / 2; cy = (ys.min() + ys.max()) / 2
        val span = max((xs.max() - xs.min()) / size.width, (ys.max() - ys.min()) / size.height) * 1.5
        zoom = if (span <= 0) 16.0 else (ln(1 / (span * TILE * scale)) / ln(2.0)).coerceIn(2.0, 16.0)
        fitted = true
    }
    fun wpx() = TILE * scale * 2.0.pow(zoom)

    val pin = MaterialTheme.colorScheme.secondary
    val label = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true } }
    val clusters = remember(pts, zoom.times(4).roundToInt()) {
        val w = TILE * scale * 2.0.pow(zoom.times(4).roundToInt() / 4.0); val r = 46 * density
        val out = ArrayList<Triple<Double, Double, MutableList<Record>>>()
        for (p in pts) {
            val x = Geo.tileX(p.lon!!, 0.0); val y = Geo.tileY(p.lat!!, 0.0)
            val c = out.firstOrNull { hypot((it.first - x) * w, (it.second - y) * w) < r }
            if (c != null) c.third.add(p) else out.add(Triple(x, y, mutableListOf(p)))
        }
        out
    }
    Box(modifier.clipToBounds().background(MaterialTheme.colorScheme.surfaceVariant)) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Map with ${pts.size} photos" }
            .pointerInput(clusters) {
                detectTapGestures(onDoubleTap = { zoom = min(18.0, zoom + 1) }) { o ->
                    val w = wpx()
                    clusters.minByOrNull { hypot((it.first - cx) * w + size.width / 2 - o.x, (it.second - cy) * w + size.height / 2 - 16 * density - o.y) }
                        ?.takeIf { hypot((it.first - cx) * w + size.width / 2 - o.x, (it.second - cy) * w + size.height / 2 - 16 * density - o.y) < 34 * density }
                        ?.let { onOpen(it.third) }
                }
            }
            .pointerInput(Unit) {
                detectTransformGestures { c, pan, z, _ ->
                    val old = wpx()
                    val fx = cx + (c.x - size.width / 2) / old; val fy = cy + (c.y - size.height / 2) / old
                    zoom = (zoom + ln(z.toDouble()) / ln(2.0)).coerceIn(2.0, 18.0)
                    val w = wpx()
                    cx = fx - (c.x + pan.x - size.width / 2) / w; cy = (fy - (c.y + pan.y - size.height / 2) / w).coerceIn(0.0, 1.0)
                    cx -= floor(cx)
                }
            }) {
            size = IntSize(this.size.width.toInt(), this.size.height.toInt())
            tick
            val z = floor(zoom + .25).toInt().coerceIn(2, 18); val n = 1 shl z
            val w = wpx(); val t = w / n
            val left = cx * w - size.width / 2; val top = cy * w - size.height / 2
            for (ty in floor(top / t).toInt()..floor((top + size.height) / t).toInt()) {
                if (ty !in 0 until n) continue
                for (tx in floor(left / t).toInt()..floor((left + size.width) / t).toInt()) {
                    val mx = Math.floorMod(tx, n)
                    val b = vm.tiles.peek(style, z, mx, ty)
                    if (b == null) { if (tick >= 0) scope.launch { if (vm.tiles.tile(style, z, mx, ty) != null) tick++ } }
                    else {
                        val x0 = floor(tx * t - left).toInt(); val y0 = floor(ty * t - top).toInt()
                        drawImage(b.asImageBitmap(), dstOffset = IntOffset(x0, y0), dstSize = IntSize(floor((tx + 1) * t - left).toInt() - x0, floor((ty + 1) * t - top).toInt() - y0))
                    }
                }
            }
            for ((x, y, rs) in clusters) {
                val px = ((x - cx) * w + size.width / 2).toFloat(); val py = ((y - cy) * w + size.height / 2).toFloat()
                if (px < -60 || py < -60 || px > size.width + 60 || py > size.height + 90) continue
                val r = (if (rs.size > 1) 17 else 13) * density; val c = Offset(px, py - r * 1.25f)
                val tail = androidx.compose.ui.graphics.Path().apply { moveTo(px - r * .6f, c.y + r * .6f); lineTo(px, py); lineTo(px + r * .6f, c.y + r * .6f); close() }
                drawCircle(Color.White, r + 2 * density, c); drawPath(tail, pin); drawCircle(pin, r, c)
                if (rs.size > 1) { label.textSize = 14 * density; label.color = android.graphics.Color.WHITE; drawIntoCanvas { it.nativeCanvas.drawText("${rs.size}", c.x, c.y + 5 * density, label) } }
                else drawCircle(Color.White, r * .4f, c)
            }
        }
        Text(if (style == MapStyle.STREET) "© OpenStreetMap contributors" else "Esri, Maxar, Earthstar Geographics",
            Modifier.align(Alignment.BottomStart).background(Color(0xB3FFFFFF)).padding(horizontal = 6.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall, color = Color(0xFF13262C))
    }
}

@Composable fun NamePlace(vm: AppVm, lat: Double, lon: Double, hint: String, close: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var radius by remember { mutableIntStateOf(60) }
    AlertDialog(onDismissRequest = close, title = { Text(tr("Name this place")) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(tr("New photos taken here show this name and go into its own folder."), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(name, { name = it.take(50) }, Modifier.fillMaxWidth(), label = { Text(tr("Name")) }, placeholder = { Text(hint) }, singleLine = true)
            Text(tr("How far it reaches"), style = MaterialTheme.typography.labelLarge)
            Choice(listOf(30, 60, 150, 400), radius, { "$it m" }) { radius = it }
        }
    }, confirmButton = { TextButton({ vm.addSpot(name, lat, lon, radius); close() }, enabled = name.isNotBlank()) { Text(tr("Save place")) } },
        dismissButton = { TextButton(close) { Text(tr("Cancel")) } })
}
