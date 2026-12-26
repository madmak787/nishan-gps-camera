package me.khanamir.nishan.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.OrientationEventListener
import android.view.Surface
import android.view.TextureView
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Grid3x3
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Timer10
import androidx.compose.material.icons.rounded.Timer3
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import me.khanamir.nishan.AppVm
import me.khanamir.nishan.Screen
import me.khanamir.nishan.core.Geo
import me.khanamir.nishan.core.Ratio
import me.khanamir.nishan.core.Record
import me.khanamir.nishan.core.Tune
import me.khanamir.nishan.core.Activities
import me.khanamir.nishan.core.Words
import me.khanamir.nishan.core.tr
import me.khanamir.nishan.data.Locator
import me.khanamir.nishan.render.Assets
import me.khanamir.nishan.render.Filters
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

private enum class Tray { NONE, WORK, STAMP, LOOK, DETAILS }

private suspend fun provider(c: Context): ProcessCameraProvider = suspendCancellableCoroutine { k ->
    val f = ProcessCameraProvider.getInstance(c)
    f.addListener({ runCatching { f.get() }.onSuccess { k.resume(it) }.onFailure { k.resumeWithException(it) } }, ContextCompat.getMainExecutor(c))
}

@Composable fun CameraScreen(vm: AppVm, volume: Int) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val st = vm.settings

    var front by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var turn by remember { mutableIntStateOf(0) } // how the phone is held, in degrees clockwise
    var tray by remember { mutableStateOf(Tray.NONE) }
    var count by remember { mutableIntStateOf(0) }
    var ghost by remember { mutableStateOf(false) }
    var focusAt by remember { mutableStateOf<Offset?>(null) }
    var firing by remember { mutableStateOf(false) }
    val blink = remember { Animatable(0f) }

    val view = remember { PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val sel = remember { ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build() }
    val capture = remember { ImageCapture.Builder().setResolutionSelector(sel).setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).setJpegQuality(95).build() }

    LaunchedEffect(front) {
        problem = null
        try {
            val p = provider(ctx)
            val want = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            val use = if (p.hasCamera(want)) want else if (front) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
            p.unbindAll()
            val preview = Preview.Builder().setResolutionSelector(sel).build().also { it.surfaceProvider = view.surfaceProvider }
            camera = p.bindToLifecycle(owner, use, preview, capture)
            zoom = 1f
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { problem = tr("The camera could not start. Close other camera apps and try again.") }
    }
    DisposableEffect(Unit) {
        val o = object : OrientationEventListener(ctx) {
            override fun onOrientationChanged(d: Int) {
                if (d == ORIENTATION_UNKNOWN) return
                // Leave a dead zone so the stamp does not flicker around 45 degrees.
                val near = ((d + 45) / 90 % 4) * 90
                val off = abs(((d - near + 540) % 360) - 180)
                if (off < 32 && near != turn) turn = near
            }
        }
        o.enable()
        onDispose { o.disable(); runCatching { ProcessCameraProvider.getInstance(ctx).get().unbindAll() } }
    }
    LaunchedEffect(turn) { capture.targetRotation = when (turn) { 90 -> Surface.ROTATION_270; 180 -> Surface.ROTATION_180; 270 -> Surface.ROTATION_90; else -> Surface.ROTATION_0 } }
    LaunchedEffect(st.flash, camera) {
        capture.flashMode = when (st.flash) { 1 -> ImageCapture.FLASH_MODE_AUTO; 2 -> ImageCapture.FLASH_MODE_ON; else -> ImageCapture.FLASH_MODE_OFF }
        runCatching { camera?.cameraControl?.enableTorch(st.flash == 3) }
    }
    // The filter is put on the camera picture itself, so the preview matches the saved photo.
    LaunchedEffect(st.filter, camera) {
        repeat(20) {
            val t = view.getChildAt(0) as? TextureView
            if (t != null) { t.setLayerPaint(Paint().apply { if (st.filter != "none") colorFilter = ColorMatrixColorFilter(Filters.matrix(Tune(st.filter))) }); return@LaunchedEffect }
            delay(150)
        }
    }

    val rec by produceState(vm.live()) { while (true) { value = vm.live(); delay(350) } }

    fun fire() {
        if (firing || camera == null || count > 0) return
        scope.launch {
            firing = true
            try {
                for (i in st.timer downTo 1) { count = i; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); delay(1000) }
                count = 0
                val r = vm.live(); val wasFront = front
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                launch { blink.snapTo(.7f); blink.animateTo(0f, tween(260)) }
                val (bytes, rot) = suspendCancellableCoroutine<Pair<ByteArray, Int>> { k ->
                    capture.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val b = image.planes[0].buffer; b.rewind(); val a = ByteArray(b.remaining()); b.get(a)
                            val d = image.imageInfo.rotationDegrees; image.close()
                            if (k.isActive) k.resume(a to d)
                        }
                        override fun onError(e: ImageCaptureException) { if (k.isActive) k.resumeWithException(e) }
                    })
                }
                vm.shoot(bytes, rot, r, wasFront)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { vm.message = tr("The photo could not be taken. Try again.") }
            finally { count = 0; firing = false }
        }
    }
    val firstVolume = remember { volume }
    LaunchedEffect(volume) { if (volume != firstVolume) fire() }

    // The most recent photo taken within 50 m, for lining up a before-and-after shot.
    val previous = remember(vm.photos.size, rec.lat?.times(4000)?.toInt(), rec.lon?.times(4000)?.toInt()) {
        if (!rec.hasFix) null else vm.photos.firstOrNull { it.hasFix && !it.imported && Geo.distance(it.lat!!, it.lon!!, rec.lat!!, rec.lon!!) < 50 }
    }
    val ghostImg by produceState<Bitmap?>(null, ghost, previous?.id) {
        value = if (!ghost || previous == null) null else withContext(Dispatchers.IO) { vm.pics.cleanFile(previous)?.let { vm.pics.decode(it.readBytes(), maxSide = 1280) } ?: vm.pics.large(previous, 1280) }
    }

    Column(Modifier.fillMaxSize().background(Cam.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Tool(listOf(Icons.Rounded.FlashOff, Icons.Rounded.FlashAuto, Icons.Rounded.FlashOn, Icons.Rounded.FlashlightOn)[st.flash.coerceIn(0, 3)],
                tr("Flash") + " " + listOf("off", "auto", "on", "torch")[st.flash.coerceIn(0, 3)], st.flash != 0) { vm.set { it.copy(flash = (it.flash + 1) % 4) } }
            Tool(when (st.timer) { 0 -> Icons.Rounded.TimerOff; 3 -> Icons.Rounded.Timer3; 10 -> Icons.Rounded.Timer10; else -> Icons.Rounded.Timer }, "${tr("Timer")} ${st.timer}", st.timer != 0) {
                vm.set { it.copy(timer = when (it.timer) { 0 -> 3; 3 -> 10; else -> 0 }) } }
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { vm.set { it.copy(ratio = Ratio.entries[(it.ratio.ordinal + 1) % 3]) } }
                .semantics { contentDescription = "${tr("Photo shape")} ${st.ratio.label}" }, Alignment.Center) { Text(st.ratio.label, color = Cam.text, fontFamily = Rajdhani, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
            Tool(Icons.Rounded.Grid3x3, tr("Grid"), st.grid) { vm.set { it.copy(grid = !it.grid) } }
            if (previous != null) Tool(Icons.Rounded.AutoAwesomeMotion, tr("Show the last photo from here"), ghost) { ghost = !ghost }
            Tool(Icons.Rounded.Settings, tr("Settings"), false) { vm.open(Screen.Settings) }
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            val r = st.ratio.v
            val w = minOf(maxWidth, maxHeight * r); val h = w / r
            Box(Modifier.size(w, h).clip(RoundedCornerShape(10.dp)).clipToBounds().background(Color.Black)
                .pointerInput(camera) {
                    detectTransformGestures { _, _, z, _ ->
                        val c = camera ?: return@detectTransformGestures; val s = c.cameraInfo.zoomState.value ?: return@detectTransformGestures
                        zoom = (zoom * z).coerceIn(s.minZoomRatio, minOf(s.maxZoomRatio, 20f)); c.cameraControl.setZoomRatio(zoom)
                    }
                }
                .pointerInput(camera) {
                    detectTapGestures { o ->
                        focusAt = o
                        camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(view.meteringPointFactory.createPoint(o.x, o.y)).setAutoCancelDuration(4, TimeUnit.SECONDS).build())
                    }
                }) {
                AndroidView({ view }, Modifier.fillMaxSize())
                ghostImg?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .38f) }
                Canvas(Modifier.fillMaxSize()) {
                    if (st.grid) for (i in 1..2) {
                        drawLine(Color(0x73FFFFFF), Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 1f)
                        drawLine(Color(0x73FFFFFF), Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 1f)
                    }
                    if (st.level) {
                        val a = ((vm.locator.roll + 45 + 360) % 90) - 45; val ok = abs(a) < 1f; val c = if (ok) Cam.good else Color.White
                        drawLine(Color(0x66FFFFFF), Offset(size.width * .22f, center.y), Offset(size.width * .3f, center.y), 2f)
                        drawLine(Color(0x66FFFFFF), Offset(size.width * .7f, center.y), Offset(size.width * .78f, center.y), 2f)
                        rotate(if (ok) 0f else -a) { drawLine(c, Offset(size.width * .32f, center.y), Offset(size.width * .68f, center.y), if (ok) 5f else 3f) }
                    }
                }
                Stamp(vm, rec, turn)
                focusAt?.let { f ->
                    LaunchedEffect(f) { delay(1100); focusAt = null }
                    Box(Modifier.offset { IntOffset((f.x - 32.dp.toPx()).toInt(), (f.y - 32.dp.toPx()).toInt()) }.size(64.dp).border(1.5.dp, Cam.orange, RoundedCornerShape(12.dp)))
                }
                if (blink.value > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = blink.value)))
                if (count > 0) Text("$count", Modifier.align(Alignment.Center), color = Color.White, fontFamily = Rajdhani, fontWeight = FontWeight.Bold, fontSize = 120.sp)
                problem?.let { Text(it, Modifier.align(Alignment.Center).padding(28.dp), color = Cam.text, style = MaterialTheme.typography.bodyLarge) }
                val z = camera?.cameraInfo?.zoomState?.value
                if (z != null) Column(Modifier.align(when { turn == 270 -> Alignment.BottomEnd; turn == 90 -> Alignment.BottomStart; st.style.top != (turn == 180) -> Alignment.BottomEnd; else -> Alignment.TopEnd }).padding(8.dp), Arrangement.spacedBy(6.dp)) {
                    val steps = listOf(z.minZoomRatio, 1f, 2f).filter { it >= z.minZoomRatio && it <= z.maxZoomRatio }.distinct()
                    if (steps.size > 1) for (v in steps) {
                        val on = abs(zoom - v) < .05f
                        Box(Modifier.size(42.dp).clip(CircleShape).background(if (on) Cam.text else Color(0xB30B1316)).clickable { zoom = v; camera?.cameraControl?.setZoomRatio(v) }, Alignment.Center) {
                            Text(if (v < 1f) String.format(Locale.US, "%.1f", v).removePrefix("0") else "${v.toInt()}x", color = if (on) Cam.bg else Cam.text, fontFamily = Rajdhani, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
                GpsChip(vm, rec, Modifier.align(when { turn == 270 -> Alignment.TopEnd; turn == 90 -> Alignment.TopStart; st.style.top != (turn == 180) -> Alignment.BottomStart; else -> Alignment.TopStart }).padding(10.dp))
            }
        }

        Column(Modifier.fillMaxWidth().heightIn(min = 184.dp), verticalArrangement = Arrangement.Center) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                for ((t, l) in listOf(Tray.WORK to tr("Work"), Tray.STAMP to tr("Stamp"), Tray.LOOK to tr("Filter"), Tray.DETAILS to tr("Details"))) Pill(l, tray == t) { tray = if (tray == t) Tray.NONE else t }
            }
            when (tray) {
                Tray.NONE -> Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    val last = vm.photos.firstOrNull()
                    Box(Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)).background(Cam.panel).clickable(onClickLabel = tr("Open photos")) { vm.open(Screen.Library) }, Alignment.Center) {
                        if (last != null) Thumb(vm, last, Modifier.fillMaxSize(), 200) else Icon(Icons.Rounded.PhotoLibrary, tr("Photos"), tint = Cam.text)
                        if (vm.working > 0) Box(Modifier.fillMaxSize().background(Color(0x99000000)), Alignment.Center) { CircularProgressIndicator(Modifier.size(26.dp), color = Cam.orange, strokeWidth = 3.dp) }
                    }
                    Shutter(firing) { fire() }
                    Box(Modifier.size(58.dp).clip(CircleShape).background(Cam.panel).clickable { front = !front }, Alignment.Center) { Icon(Icons.Rounded.Cameraswitch, tr("Switch camera"), tint = Cam.text) }
                }
                Tray.WORK -> WorkTray(st.work) { w -> vm.set { it.copy(work = if (it.work == w) "" else w, present = if (it.work == w) it.present else "") }; tray = Tray.NONE }
                Tray.STAMP -> Box(Modifier.fillMaxWidth()) {
                    Column {
                        TemplateRow(vm, rec, st.style, Assets(vm.map, vm.logo.takeIf { st.style.logo }), PaddingValues(horizontal = 12.dp), true) { t -> vm.style { it.copy(template = t) } }
                        Row(Modifier.padding(horizontal = 4.dp)) {
                            TextButton({ vm.open(Screen.StampEditor) }) { Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp), tint = Cam.text); Spacer(Modifier.width(8.dp)); Text(tr("Change what it shows"), color = Cam.text) }
                        }
                    }
                }
                Tray.LOOK -> FilterRow(null, st.filter, PaddingValues(horizontal = 12.dp, vertical = 14.dp), true) { f -> vm.set { it.copy(filter = f) } }
                Tray.DETAILS -> DetailsTray(vm, rec)
            }
        }
    }
}

@Composable private fun Stamp(vm: AppVm, rec: Record, turn: Int) {
    val a = Assets(vm.map.takeIf { rec.hasFix }, vm.logo.takeIf { rec.style.logo })
    Canvas(Modifier.fillMaxSize()) {
        drawIntoCanvas {
            val c = it.nativeCanvas; val w = size.width; val h = size.height
            c.save()
            when (turn) {
                90 -> { c.translate(0f, h); c.rotate(-90f); vm.renderer.draw(c, h, w, rec, rec.style, a) }
                270 -> { c.translate(w, 0f); c.rotate(90f); vm.renderer.draw(c, h, w, rec, rec.style, a) }
                180 -> { c.translate(w, h); c.rotate(180f); vm.renderer.draw(c, w, h, rec, rec.style, a) }
                else -> vm.renderer.draw(c, w, h, rec, rec.style, a)
            }
            c.restore()
        }
    }
}

@Composable private fun GpsChip(vm: AppVm, r: Record, m: Modifier) {
    val acc = r.acc
    val l = vm.locator
    var help by remember { mutableStateOf(false) }
    val (c, t) = when {
        l.permission == Locator.Permission.NONE -> Cam.warn to tr("Allow location")
        !l.enabled -> Cam.warn to tr("Turn on location")
        r.mock -> Cam.warn to tr("Test location in use")
        !r.hasFix && l.waiting >= 15 -> Cam.warn to tr("No location yet. Tap for help")
        !r.hasFix -> Cam.warn to tr("Finding you")
        l.permission == Locator.Permission.ROUGH -> Cam.warn to tr("Allow precise location")
        acc!! <= 15 -> Cam.good to "GPS ±${acc.toInt().coerceAtLeast(1)} m"
        acc <= 60 -> Cam.good to "GPS ±${acc.toInt()} m, ${tr("improving")}"
        else -> Cam.warn to "${tr("Rough")} ±${acc.toInt()} m"
    }
    Row(m.clip(RoundedCornerShape(8.dp)).background(Color(0xB30B1316)).clickable { help = true }.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.LocationOn, null, Modifier.size(15.dp), tint = c); Spacer(Modifier.width(5.dp)); Text(t, color = Cam.text, style = MaterialTheme.typography.labelMedium)
    }
    if (help) LocationHelp(vm, r) { help = false }
}

@Composable private fun Shutter(busy: Boolean, fire: () -> Unit) = Box(Modifier.size(82.dp).clip(CircleShape).border(4.dp, Cam.text, CircleShape)
    .clickable(enabled = !busy, role = Role.Button, onClick = fire).semantics { contentDescription = tr("Take photo") }, Alignment.Center) {
    Box(Modifier.size(if (busy) 52.dp else 64.dp).clip(CircleShape).background(Cam.orange))
}

@Composable private fun Tool(i: ImageVector, d: String, on: Boolean, click: () -> Unit) = IconButton(click) { Icon(i, d, tint = if (on) Cam.orange else Cam.text) }

@Composable private fun Pill(t: String, on: Boolean, click: () -> Unit) = Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Cam.text else Cam.panel).clickable(onClick = click).padding(horizontal = 15.dp, vertical = 9.dp), Alignment.Center) {
    Text(t, color = if (on) Cam.bg else Cam.text, style = MaterialTheme.typography.labelLarge)
}

@Composable private fun DetailsTray(vm: AppVm, r: Record) {
    var naming by remember { mutableStateOf(false) }
    val st = vm.settings
    val colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Cam.text, unfocusedTextColor = Cam.text, focusedBorderColor = Cam.orange, unfocusedBorderColor = Cam.line, focusedLabelColor = Cam.orange, unfocusedLabelColor = Cam.dim, cursorColor = Cam.orange)
    Column(Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(st.present, { v -> vm.set { it.copy(present = v.filter(Char::isDigit).take(4)) } }, Modifier.weight(1f), label = { Text(tr("People present")) }, singleLine = true, colors = colors, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(st.note, { v -> vm.set { it.copy(note = v.take(120)) } }, Modifier.weight(1f), label = { Text(tr("Note")) }, singleLine = true, colors = colors)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("This place"), color = Cam.dim, style = MaterialTheme.typography.labelSmall)
                Text(if (r.hasFix) placeName(r) else tr("Finding you"), color = Cam.text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (r.spot.isNotBlank()) Icon(Icons.Rounded.Check, tr("Saved place"), tint = Cam.good)
            else TextButton({ naming = true }, enabled = r.hasFix) { Text(tr("Name this place"), color = if (r.hasFix) Cam.orange else Cam.dim) }
        }
    }
    if (naming && r.hasFix) { val at = remember { r.lat!! to r.lon!! }; NamePlace(vm, at.first, at.second, tr("Anganwadi centre")) { naming = false } }
}

/** Two rows of large buttons, one for each kind of work. */
@Composable private fun WorkTray(now: String, pick: (String) -> Unit) = Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
    for (row in Activities.all.chunked(6)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (a in row) {
            val on = a.id == now
            Column(Modifier.size(104.dp, 74.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Cam.orange else Cam.panel).clickable { pick(a.id) }.semantics { selected = on }.padding(6.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Icon(workIcon(a.id), null, Modifier.size(24.dp), tint = if (on) Cam.bg else Cam.text)
                Text(if (Words.hi) a.hi else a.en, color = if (on) Cam.bg else Cam.text, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}
