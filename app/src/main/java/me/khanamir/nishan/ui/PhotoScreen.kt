package me.khanamir.nishan.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.khanamir.nishan.AppVm
import me.khanamir.nishan.Screen
import me.khanamir.nishan.core.Activities
import me.khanamir.nishan.core.CoordFmt
import me.khanamir.nishan.core.Hide
import me.khanamir.nishan.core.Words
import me.khanamir.nishan.core.tr
import me.khanamir.nishan.core.Geo
import me.khanamir.nishan.core.Record
import me.khanamir.nishan.core.Seal
import me.khanamir.nishan.core.Tune
import me.khanamir.nishan.render.Assets
import me.khanamir.nishan.render.Filters

private fun full(t: Long) = Words.date("EEE, d MMM yyyy, h:mm:ss a", t)

@Composable fun PhotoScreen(vm: AppVm, id: Long) {
    val ctx = LocalContext.current
    val list = vm.photos
    if (list.isEmpty()) { LaunchedEffect(Unit) { vm.back() }; return }
    val pager = rememberPagerState(list.indexOfFirst { it.id == id }.coerceAtLeast(0)) { list.size }
    val r = list.getOrNull(pager.currentPage) ?: return
    var zoomed by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize(), color = Cam.bg, contentColor = Cam.text) {
        Column(Modifier.fillMaxSize()) {
            Bar(workName(r).ifBlank { placeName(r) }, { vm.back() }, full(r.taken))
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), userScrollEnabled = !zoomed, key = { list.getOrNull(it)?.id ?: it }) { i ->
                list.getOrNull(i)?.let { p -> ZoomImage(vm, p) { if (i == pager.currentPage) zoomed = it } }
            }
            Column(Modifier.fillMaxWidth().fillMaxHeight(.3f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                if (r.place.address.isNotBlank()) Text(r.place.address, style = MaterialTheme.typography.bodyLarge)
                if (r.hasFix) Fact(tr("Position"), Geo.format(r.lat!!, r.lon!!, CoordFmt.DECIMAL) + "  (${tr("tap to copy")})") {
                    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(tr("Position"), "${r.lat}, ${r.lon}")); vm.message = "Position copied"
                }
                Fact(tr("Time from"), tr(r.timeSource.label))
                listOf(tr("Accuracy") to r.acc?.let { "±${it.toInt().coerceAtLeast(1)} m" }, "Facing" to r.bearing?.let { Geo.compass(it) }, "Height" to r.alt?.let { "${it.toInt()} m" },
                    tr("Centre") to listOf(r.centre, r.code).filter { it.isNotBlank() }.joinToString(", "), tr("Present") to r.present, tr("Weather") to r.temp, tr("Note") to r.note, tr("Taken by") to r.person, tr("Folder") to "Pictures/${r.folder}").forEach { (k, v) -> if (!v.isNullOrBlank()) Fact(k, v) }
                if (r.mock) Text(tr("The phone was using a test (mock) location."), color = Cam.warn)
                if (r.imported) Text(tr("Imported from the gallery, so it has no seal."), color = Cam.warn)
                if (r.hasFix && r.spot.isBlank()) TextButton({ naming = true }, contentPadding = PaddingValues(0.dp)) { Text(tr("Name this place"), color = Cam.orange) }
            }
            Row(Modifier.fillMaxWidth().background(Cam.panel).navigationBarsPadding().padding(vertical = 4.dp), Arrangement.SpaceEvenly) {
                Act(Icons.Rounded.Share, tr("Share")) { ctx.startActivity(Intent.createChooser(vm.share(setOf(r.id)), null)) }
                Act(Icons.Rounded.Edit, tr("Edit")) { if (vm.pics.cleanFile(r) != null) vm.open(Screen.Edit(r.id)) else vm.message = tr("No clean copy was kept, so this photo cannot be edited") }
                if (r.hasFix) Act(Icons.Rounded.Directions, tr("Go there")) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Geo.mapsLink(r.lat!!, r.lon!!)))) } }
                Act(Icons.Rounded.Delete, tr("Delete")) { deleting = true }
            }
        }
    }
    if (deleting) DeleteDialog(1, { deleting = false }) { deleting = false; vm.delete(setOf(r.id)) }
    if (naming && r.hasFix) NamePlace(vm, r.lat!!, r.lon!!, tr("Anganwadi centre")) { naming = false }
}

@Composable private fun Fact(k: String, v: String, click: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth().let { if (click != null) it.clickable(onClick = click) else it }) {
    Text(tr(k), Modifier.width(92.dp), color = Cam.dim, style = MaterialTheme.typography.bodyMedium); Text(v, style = MaterialTheme.typography.bodyMedium)
}
@Composable private fun Act(i: ImageVector, t: String, go: () -> Unit) = Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = go).padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(i, null, tint = Cam.text); Text(t, style = MaterialTheme.typography.labelMedium, color = Cam.text)
}

@Composable private fun ZoomImage(vm: AppVm, r: Record, onZoom: (Boolean) -> Unit) {
    val b by produceState<Bitmap?>(null, r.uri) { value = withContext(Dispatchers.IO) { vm.pics.large(r, 2400) } }
    var s by remember(r.uri) { mutableFloatStateOf(1f) }
    var o by remember(r.uri) { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().clipToBounds()
        .pointerInput(r.uri) { detectTapGestures(onDoubleTap = { if (s > 1f) { s = 1f; o = Offset.Zero } else s = 2.6f; onZoom(s > 1f) }) }
        .pointerInput(r.uri) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val e = awaitPointerEvent(); val many = e.changes.count { it.pressed } > 1
                    if (many || s > 1f) {
                        s = (s * e.calculateZoom()).coerceIn(1f, 8f)
                        val mx = size.width * (s - 1) / 2; val my = size.height * (s - 1) / 2; val p = o + e.calculatePan()
                        o = Offset(p.x.coerceIn(-mx, mx), p.y.coerceIn(-my, my))
                        onZoom(s > 1.02f); e.changes.forEach { if (it.pressed) it.consume() }
                    }
                } while (e.changes.any { it.pressed })
            }
        }, Alignment.Center) {
        val x = b
        if (x == null) CircularProgressIndicator(color = Cam.orange)
        else Image(x.asImageBitmap(), workName(r).ifBlank { placeName(r) }, Modifier.fillMaxSize().graphicsLayer { scaleX = s; scaleY = s; translationX = o.x; translationY = o.y }, contentScale = ContentScale.Fit)
    }
}

@Composable fun EditScreen(vm: AppVm, id: Long) {
    val r = vm.photos.firstOrNull { it.id == id } ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    var style by remember { mutableStateOf(r.style) }
    var tune by remember { mutableStateOf(r.tune) }
    var note by remember { mutableStateOf(r.note) }
    var work by remember { mutableStateOf(r.work) }
    var present by remember { mutableStateOf(r.present) }
    var hide by remember { mutableStateOf(r.hide) }
    var hideR by remember { mutableFloatStateOf(.07f) }
    var tab by remember { mutableStateOf("Faces") }
    var bare by remember { mutableStateOf(false) }
    val clean by produceState<Bitmap?>(null, id) { value = withContext(Dispatchers.IO) { vm.pics.cleanFile(r)?.let { vm.pics.decode(it.readBytes(), maxSide = 1600) } } }
    val mapPic by produceState<Bitmap?>(null, style.mapStyle, style.zoom) { value = if (r.hasFix) vm.tiles.picture(style.mapStyle, style.zoom, r.lat!!, r.lon!!) else null }
    val small = remember(clean) { clean?.let { val k = 220f / minOf(it.width, it.height); Bitmap.createScaledBitmap(it, (it.width * k).toInt(), (it.height * k).toInt(), true) } }
    val now = r.copy(note = note, work = work, present = present, tune = tune, style = style)

    Surface(Modifier.fillMaxSize(), color = Cam.bg, contentColor = Cam.text) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Bar(tr("Edit"), { vm.back() }) {
                Button({ vm.edit(id, style, tune, note.trim(), work, present, hide) { if (vm.screen == Screen.Edit(id)) vm.back() } }, enabled = vm.working == 0 && clean != null) { Text(if (vm.working > 0) tr("Saving") else tr("Save")) }
                Spacer(Modifier.width(8.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp), Alignment.Center) {
                val c = clean
                if (c == null) CircularProgressIndicator(color = Cam.orange)
                else Canvas(Modifier.aspectRatio(c.width.toFloat() / c.height, c.height > c.width).pointerInput(tab == "Faces") {
                    if (tab == "Faces") detectTapGestures { p ->
                        val short = minOf(size.width, size.height)
                        val hit = hide.lastOrNull { kotlin.math.hypot(it.x * size.width - p.x, it.y * size.height - p.y) < it.r * short }
                        hide = if (hit != null) hide - hit else hide + Hide(p.x / size.width, p.y / size.height, hideR)
                    } else detectTapGestures(onPress = { bare = true; tryAwaitRelease(); bare = false })
                }) {
                    drawIntoCanvas {
                        val n = it.nativeCanvas
                        n.drawBitmap(c, null, android.graphics.RectF(0f, 0f, size.width, size.height), Filters.paint(if (bare) Tune() else tune))
                        if (!bare) Filters.hide(n, c, hide, size.width, size.height, Filters.paint(tune))
                        if (!bare) vm.renderer.draw(n, size.width, size.height, now, style, Assets(mapPic, vm.logo.takeIf { style.logo }))
                    }
                }
            }
            Text(if (tab == "Faces") tr("Tap a face to hide it. Tap again to show it.") else tr("Hold the photo to see the original"), Modifier.align(Alignment.CenterHorizontally).padding(6.dp), color = Cam.dim, style = MaterialTheme.typography.bodySmall)
            Column(Modifier.fillMaxWidth().navigationBarsPadding().height(232.dp)) {
                CompositionLocalProvider(LocalContentColor provides Cam.text) {
                    Choice(listOf("Faces", "Filter", "Adjust", "Stamp", "Text"), tab, { it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp)) { tab = it }
                    when (tab) {
                        "Faces" -> Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                            Text(tr("Hide faces before sharing photos of children outside your work."), color = Cam.dim, style = MaterialTheme.typography.bodyMedium)
                            Choice(listOf(.045f, .07f, .11f), hideR, { when { it < .05f -> "Small"; it > .1f -> "Large"; else -> "Normal" } }) { hideR = it }
                            if (hide.isNotEmpty()) TextButton({ hide = emptyList() }) { Text(tr("Show all faces"), color = Cam.orange) }
                        }
                        "Filter" -> FilterRow(small, tune.filter, PaddingValues(12.dp, 18.dp), true) { tune = tune.copy(filter = it) }
                        "Adjust" -> Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) {
                            Slide(tr("Light"), tune.bright) { tune = tune.copy(bright = it) }; Slide(tr("Contrast"), tune.contrast) { tune = tune.copy(contrast = it) }
                            Slide(tr("Colour"), tune.sat) { tune = tune.copy(sat = it) }; Slide(tr("Warmth"), tune.warm) { tune = tune.copy(warm = it) }
                        }
                        "Stamp" -> Column(Modifier.padding(top = 12.dp)) { TemplateRow(vm, now, style, Assets(mapPic, vm.logo), PaddingValues(horizontal = 12.dp), true) { style = style.copy(template = it) } }
                        else -> Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), Arrangement.spacedBy(6.dp)) {
                            val col = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedTextColor = Cam.text, unfocusedTextColor = Cam.text, focusedBorderColor = Cam.orange, unfocusedBorderColor = Cam.line, focusedLabelColor = Cam.orange, unfocusedLabelColor = Cam.dim, cursorColor = Cam.orange)
                            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                                for (a in Activities.all) Text(Activities.name(a.id, Words.hi), Modifier.clip(RoundedCornerShape(10.dp)).background(if (work == a.id) Cam.orange else Cam.panel).clickable { work = if (work == a.id) "" else a.id }.padding(14.dp, 10.dp), color = if (work == a.id) Cam.bg else Cam.text, style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedTextField(present, { v -> present = v.filter(Char::isDigit).take(4) }, Modifier.fillMaxWidth(), label = { Text(tr("People present")) }, singleLine = true, colors = col, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                            OutlinedTextField(note, { note = it.take(120) }, Modifier.fillMaxWidth(), label = { Text(tr("Note")) }, colors = col)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Slide(t: String, v: Float, on: (Float) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(t, Modifier.width(76.dp), color = Cam.text, style = MaterialTheme.typography.labelLarge)
    Slider(v, { on(if (kotlin.math.abs(it) < .04f) 0f else it) }, Modifier.weight(1f).height(44.dp), valueRange = -1f..1f,
        colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = Cam.orange, activeTrackColor = Cam.orange, inactiveTrackColor = Cam.line))
    Text("${(v * 100).toInt()}", Modifier.width(38.dp).padding(start = 8.dp), color = Cam.dim, fontFamily = Rajdhani)
}

@Composable fun CheckScreen(vm: AppVm) {
    var busy by remember { mutableStateOf(false) }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var res by remember { mutableStateOf<Seal.Result?>(null) }
    var failed by remember { mutableStateOf(false) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { if (it != null) { res = null; failed = false; uri = it } }
    LaunchedEffect(uri) { uri?.let { busy = true; res = vm.check(it); failed = res == null; busy = false } }
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Bar(tr("Check a photo"), { vm.back() })
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp), Arrangement.spacedBy(16.dp)) {
            Text(tr("Every photo taken in this app is sealed with a key kept inside this phone. Pick a photo to see if its picture, time or position was changed afterwards."), style = MaterialTheme.typography.bodyLarge)
            Button({ pick.launch(arrayOf("image/jpeg")) }, enabled = !busy) { Icon(Icons.Rounded.VerifiedUser, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)); Text(if (busy) tr("Checking") else tr("Pick a photo")) }
            if (failed) Text(tr("That file could not be read."), color = c.error)
            res?.let { x ->
                val (t, d, col) = when {
                    x.state == Seal.State.NONE -> Triple(tr("No seal"), tr("This photo was not taken in this app, or an app such as WhatsApp compressed it and removed the seal. Send photos as a document to keep it."), c.onSurface)
                    x.state == Seal.State.CHANGED -> Triple(tr("Changed"), tr("The picture is not the one that was sealed."), c.error)
                    x.thisPhone -> Triple(tr("Original"), tr("Unchanged since this phone sealed it."), c.primary)
                    else -> Triple(tr("Unchanged, other phone"), tr("The file matches its seal, but another phone made it. Only that phone can confirm the seal is its own."), c.primary)
                }
                Surface(color = c.surfaceContainer, shape = MaterialTheme.shapes.large) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), Arrangement.spacedBy(8.dp)) {
                        Text(t, style = MaterialTheme.typography.headlineSmall, color = col); Text(d)
                        x.info?.let { i ->
                            Text(tr("Sealed facts"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
                            Text(full(i.optLong("taken")) + " (" + (me.khanamir.nishan.core.TimeSource.entries.firstOrNull { it.name == i.optString("time") }?.label?.let(::tr) ?: "") + ")")
                            if (!i.isNull("lat")) Text(Geo.format(i.optDouble("lat"), i.optDouble("lon"), CoordFmt.DECIMAL))
                            i.optString("place").takeIf { it.isNotBlank() }?.let { Text(it) }
                            Text(tr("Phone") + ": " + i.optString("phone"))
                            if (i.optBoolean("mock")) Text(tr("Taken with a test (mock) location"), color = c.error)
                            if (i.optBoolean("edited")) Text(tr("Stamp, filter or note was edited in the app after it was taken"))
                        }
                    }
                }
            }
        }
    }
}
