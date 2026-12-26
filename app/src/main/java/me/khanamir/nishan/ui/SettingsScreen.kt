package me.khanamir.nishan.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import me.khanamir.nishan.AppVm
import me.khanamir.nishan.BuildConfig
import me.khanamir.nishan.Screen
import me.khanamir.nishan.core.Activities
import me.khanamir.nishan.core.CoordFmt
import me.khanamir.nishan.core.Words
import me.khanamir.nishan.core.tr
import me.khanamir.nishan.core.FolderBy
import me.khanamir.nishan.core.Lang
import me.khanamir.nishan.core.MapStyle
import me.khanamir.nishan.render.Assets

private val accents = listOf(0xFFFF6A2B, 0xFFE5383B, 0xFFFFC233, 0xFF2FB37C, 0xFF1E9BB8, 0xFF3B6FE0, 0xFFE0559A)

@Composable fun StampEditorScreen(vm: AppVm) {
    val s = vm.settings.style
    val rec by produceState(vm.live()) { while (true) { value = vm.live(); delay(700) } }
    val logo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.pickLogo(it) }
    val a = Assets(vm.map, vm.logo.takeIf { s.logo })
    Column(Modifier.fillMaxSize()) {
        Bar(tr("Your stamp"), { vm.back() })
        Canvas(Modifier.fillMaxWidth().padding(horizontal = 16.dp).aspectRatio(1.62f).clip(MaterialTheme.shapes.medium).background(scene)) { stampAt(vm.renderer, rec.copy(style = s), s, a, .75f) }
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(bottom = 24.dp)) {
            Spacer(Modifier.height(14.dp))
            TemplateRow(vm, rec, s, a, PaddingValues(horizontal = 16.dp), false) { t -> vm.style { it.copy(template = t) } }
            Head(tr("Show on the photo"))
            Toggle(tr("Map"), s.map) { v -> vm.style { it.copy(map = v) } }
            Toggle(tr("Full address"), s.address) { v -> vm.style { it.copy(address = v) } }
            Toggle(tr("Coordinates"), s.coords) { v -> vm.style { it.copy(coords = v) } }
            Toggle(tr("Date and time"), s.date) { v -> vm.style { it.copy(date = v) } }
            Toggle(tr("GPS accuracy"), s.acc) { v -> vm.style { it.copy(acc = v) } }
            Toggle(tr("Direction the camera faced"), s.bearing) { v -> vm.style { it.copy(bearing = v) } }
            Toggle(tr("Height"), s.alt) { v -> vm.style { it.copy(alt = v) } }
            Toggle(tr("Weather"), s.weather) { v -> vm.style { it.copy(weather = v) } }
            Toggle(tr("Air quality (US AQI)"), s.aqi) { v -> vm.style { it.copy(aqi = v) } }
            Toggle(tr("Plus code"), s.plus) { v -> vm.style { it.copy(plus = v) } }
            Toggle(tr("QR code that opens the location"), s.qr, tr("On the Map card, Ticket and Register stamps")) { v -> vm.style { it.copy(qr = v) } }
            Head(tr("Wording"))
            Label(tr("Language on the stamp")); Choice(Lang.entries.toList(), s.lang, { it.label }, side) { v -> vm.style { it.copy(lang = v) } }
            Label(tr("Coordinates")); Choice(CoordFmt.entries.toList(), s.coord, { it.label }, side) { v -> vm.style { it.copy(coord = v) } }
            Toggle(tr("24-hour clock"), s.h24) { v -> vm.style { it.copy(h24 = v) } }
            Head(tr("Appearance"))
            Label(tr("Map picture")); Choice(MapStyle.entries.toList(), s.mapStyle, { it.label }, side) { v -> vm.style { it.copy(mapStyle = v) } }
            Label(tr("Map distance")); Choice(listOf(15, 16, 17, 18), s.zoom, { mapOf(15 to tr("Town"), 16 to tr("Area"), 17 to tr("Street"), 18 to tr("Building"))[it]!! }, side) { v -> vm.style { it.copy(zoom = v) } }
            Label(tr("Stamp position")); Choice(listOf(false, true), s.top, { if (it) tr("Top") else tr("Bottom") }, side) { v -> vm.style { it.copy(top = v) } }
            Label(tr("Size")); Choice(listOf(.8f, 1f, 1.2f), s.scale, { when { it < 1f -> tr("Small"); it > 1f -> tr("Large"); else -> tr("Normal") } }, side) { v -> vm.style { it.copy(scale = v) } }
            Label(tr("Background strength")); Slider(s.opacity, { v -> vm.style { it.copy(opacity = v) } }, side)
            Label(tr("Pin colour"))
            Row(side, Arrangement.SpaceBetween) {
                for (c in accents) Box(Modifier.size(42.dp).clip(CircleShape).background(Color(c)).clickable { vm.style { it.copy(accent = c.toInt()) } }.semantics { contentDescription = tr("Colour") }, Alignment.Center) { if (s.accent == c.toInt()) Icon(Icons.Rounded.Check, tr("Chosen"), tint = Color.White) }
            }
            Label(tr("Your logo"))
            Row(side, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                OutlinedButton({ logo.launch(arrayOf("image/*")) }) { Text(if (vm.logo == null) tr("Choose a picture") else tr("Change picture")) }
                if (vm.logo != null) TextButton({ vm.clearLogo() }) { Text(tr("Remove")) }
            }
        }
    }
}

private val side = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
@Composable private fun Head(t: String) = Text(t, Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp), style = MaterialTheme.typography.titleLarge)
@Composable private fun Label(t: String) = Text(t, Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
@Composable private fun Toggle(t: String, on: Boolean, about: String? = null, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = set).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(t, style = MaterialTheme.typography.bodyLarge)
        if (about != null) Text(about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(on, null)
}

@Composable fun SettingsScreen(vm: AppVm) {
    val s = vm.settings
    val size by produceState(0L, vm.photos.size) { value = withContext(Dispatchers.IO) { vm.pics.cleanSize() } }
    Column(Modifier.fillMaxSize()) {
        Bar(tr("Settings"), { vm.back() })
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(bottom = 24.dp)) {
            Go(tr("Your stamp"), tr("Layout, language, map, logo")) { vm.open(Screen.StampEditor) }
            Go(tr("Check a photo"), tr("See if a photo was changed after it was taken")) { vm.open(Screen.Check) }
            Label(tr("App language")); Choice(listOf(true, false), s.hindi, { if (it) "हिन्दी" else "English" }, side) { v -> vm.set { it.copy(hindi = v, style = it.style.copy(lang = if (v) Lang.HI else Lang.EN)) } }
            Head(tr("Your centre"))
            CentreFields(vm, side)
            Head(tr("Work to do every day"))
            for (a in Activities.all) Toggle(Activities.name(a.id, Words.hi), a.id in s.daily) { on -> vm.set { x -> x.copy(daily = Activities.all.map { it.id }.filter { if (it == a.id) on else it in x.daily }) } }
            Head(tr("Filing"))
            Label(tr("Gallery folders by")); Choice(FolderBy.entries.toList(), s.folderBy, { it.label }, side) { v -> vm.set { it.copy(folderBy = v) } }
            Text(when (s.folderBy) { FolderBy.PLACE_WORK -> if (Words.hi) "Pictures/Phulwari/राज्य/क्षेत्र/जगह/काम" else "Pictures/Phulwari/State/Area/Place/Work"; FolderBy.PLACE -> if (Words.hi) "Pictures/Phulwari/राज्य/क्षेत्र/जगह" else "Pictures/Phulwari/State/Area/Place"; FolderBy.PLACE_DATE -> if (Words.hi) "Pictures/Phulwari/राज्य/क्षेत्र/जगह/तारीख" else "Pictures/Phulwari/State/Area/Place/Date" },
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Head(tr("Camera"))
            Toggle(tr("Keep a clean copy"), s.keepClean, if (Words.hi) "बाद में स्टैम्प बदलने या चेहरे छिपाने के लिए। अभी ${size / 1_000_000} MB." else "Lets you change the stamp or hide faces later. Using ${size / 1_000_000} MB.") { v -> vm.set { it.copy(keepClean = v) } }
            Label(tr("Photo size")); Choice(listOf(1280, 2048, 4096), s.photoSize, { when (it) { 1280 -> "Small"; 2048 -> "Normal"; else -> "Large" } }, side) { v -> vm.set { it.copy(photoSize = v) } }
            Text(tr("Small photos are quicker to send on slow internet."), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Toggle(tr("Level line"), s.level) { v -> vm.set { it.copy(level = v) } }
            Text(tr("The volume buttons also take a photo."), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Head(tr("Saved places"))
            if (vm.spots.isEmpty()) Text(tr("Open Details on the camera to name the place you are at."), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (p in vm.spots.toList()) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(p.name, style = MaterialTheme.typography.bodyLarge); Text("${p.radius} m", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton({ vm.removeSpot(p) }) { Icon(Icons.Rounded.Close, "Remove ${p.name}") }
            }
            Head(tr("About"))
            Text("Phulwari ${BuildConfig.VERSION_NAME}. " + (if (Words.hi) "फोटो इसी फ़ोन में रहती हैं। स्टैम्प बनाने के लिए आपकी लोकेशन नक्शा सेवा (Esri या OpenStreetMap) और Android की पता सेवा को जाती है। लोकेशन Google की लोकेशन सेवा और GPS से मिलती है। मौसम चालू हो तो करीब 1 किमी तक की लोकेशन Open-Meteo को जाती है।" else "Your photos stay on this phone. To draw the stamp, your position is sent to the map service (Esri or OpenStreetMap) and to Android's address service. Your position comes from Google's location service and GPS. If weather is on, your position rounded to about 1 km goes to Open-Meteo.") + "\n\n" + tr("This is not a government app and does not send anything to Poshan Tracker.") + "\n\nMaps: Esri, Maxar, Earthstar Geographics; © OpenStreetMap contributors. Weather: Open-Meteo.com. Fonts: Mukta and Rajdhani, SIL Open Font License.",
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable private fun Go(t: String, d: String, go: () -> Unit) = Column(Modifier.fillMaxWidth().clickable(onClick = go)) {
    Column(Modifier.padding(16.dp, 12.dp)) { Text(t, style = MaterialTheme.typography.titleMedium); Text(d, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable fun CentreFields(vm: AppVm, m: Modifier) {
    val s = vm.settings
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(s.centre, { v -> vm.set { it.copy(centre = v.take(60)) } }, m, label = { Text(tr("Centre name")) }, singleLine = true)
        OutlinedTextField(s.code, { v -> vm.set { it.copy(code = v.take(20)) } }, m, label = { Text(tr("Centre code")) }, singleLine = true)
        OutlinedTextField(s.person, { v -> vm.set { it.copy(person = v.take(40)) } }, m, label = { Text(tr("Your name")) }, singleLine = true)
    }
}
