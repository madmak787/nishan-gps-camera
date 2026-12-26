package me.khanamir.nishan.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.khanamir.nishan.AppVm
import me.khanamir.nishan.Screen
import me.khanamir.nishan.core.Activities
import me.khanamir.nishan.core.MapStyle
import me.khanamir.nishan.core.Words
import me.khanamir.nishan.core.photosWord
import me.khanamir.nishan.core.tr
import me.khanamir.nishan.core.Record
import me.khanamir.nishan.data.ExportKind

private data class Group(val key: String, val name: String, val state: String, val list: List<Record>)

private fun groupsOf(all: List<Record>) = all.groupBy { r -> (if (r.hasFix) r.place.state else "") + "|" + placeName(r) }
    .map { (k, v) -> Group(k, placeName(v[0]), v[0].place.state.ifBlank { tr("Not filed yet") }, v) }

private fun day(t: Long) = Words.date("EEEE, d MMMM yyyy", t)

fun Record.matches(q: String): Boolean = q.isBlank() || q.trim().split(" ").filter { it.isNotBlank() }.all { w ->
    listOf(spot, place.address, place.area, place.city, place.state, place.pin, note, person, day(taken), Activities.name(work, true), Activities.name(work, false), centre).any { it.contains(w, true) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable fun LibraryScreen(vm: AppVm) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableStateOf("Today") }
    var q by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf(setOf<Long>()) }
    var exporting by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var cluster by remember { mutableStateOf<List<Record>?>(null) }
    var mapStyle by rememberSaveable { mutableStateOf(MapStyle.STREET) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.import(it) }
    // Android hides the position inside gallery photos without this. Asked only when importing.
    val mediaLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { importer.launch(arrayOf("image/*")) }

    val all = vm.photos.toList()
    val found = remember(all, q) { all.filter { it.matches(q) } }
    val groups = remember(found) { groupsOf(found) }
    val group = groups.firstOrNull { it.key == openKey }
    val shown = group?.list ?: found

    BackHandler(group != null || searching) { if (group != null) openKey = null else { searching = false; q = "" } }
    BackHandler(picked.isNotEmpty()) { picked = emptySet() }

    fun tap(r: Record) { if (picked.isEmpty()) vm.open(Screen.Photo(r.id)) else picked = if (r.id in picked) picked - r.id else picked + r.id }
    fun hold(r: Record) { picked = picked + r.id }

    Column(Modifier.fillMaxSize()) {
        if (picked.isNotEmpty()) Row(Modifier.fillMaxWidth()) {
            Bar("${picked.size} selected", { picked = emptySet() }) {
                IconButton({ picked = shown.map { it.id }.toSet() }) { Icon(Icons.Rounded.SelectAll, tr("Select all")) }
                IconButton({ ctx.startActivity(Intent.createChooser(vm.share(picked), null)) }) { Icon(Icons.Rounded.Share, tr("Share")) }
                IconButton({ exporting = true }) { Icon(Icons.Rounded.Download, tr("Download as")) }
                IconButton({ deleting = true }) { Icon(Icons.Rounded.Delete, tr("Delete")) }
            }
        } else Bar(group?.name ?: tr("Photos"), { if (group != null) openKey = null else vm.back() }, sub = if (group != null) "${count(group.list.size)}, ${group.state}" else null) {
            if (group == null) {
                IconButton({ searching = !searching; q = "" }) { Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, tr("Search")) }
                IconButton({ mediaLocation.launch(android.Manifest.permission.ACCESS_MEDIA_LOCATION) }) { Icon(Icons.Rounded.AddPhotoAlternate, tr("Stamp photos from the gallery")) }
                IconButton({ vm.open(Screen.Check) }) { Icon(Icons.Rounded.VerifiedUser, tr("Check a photo's seal")) }
            }
            if (shown.isNotEmpty()) IconButton({ picked = shown.map { it.id }.toSet(); exporting = true }) { Icon(Icons.Rounded.Download, tr("Download these")) }
        }

        if (group == null) {
            if (searching) OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text(tr("Work, place, note or date")) }, singleLine = true)
            Choice(listOf("Today", "Places", "Dates", "Map"), tab, { it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) { tab = it }
            val wait = vm.pending.size
            if (wait > 0 && picked.isEmpty()) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primaryContainer).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (Words.hi) "$wait फोटो में पता जोड़ना बाकी है" else "${count(wait)} without an address", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                TextButton({ vm.fillAddresses() }) { Text(tr("Add now")) }
            }
        }

        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp
        when {
            group == null && tab == "Today" && !searching -> TodayTab(vm, bottom)
            all.isEmpty() -> Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(tr("No photos yet"), style = MaterialTheme.typography.titleLarge)
                Text(tr("Take one and it will be filed here by state, area and place."), Modifier.padding(top = 6.dp, bottom = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Button({ vm.back() }) { Text(tr("Open camera")) }
            }
            found.isEmpty() -> Text(tr("Nothing found"), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            group == null && tab == "Map" -> Box(Modifier.fillMaxSize()) {
                SlippyMap(vm, found, mapStyle, Modifier.fillMaxSize()) { cluster = it }
                Choice(MapStyle.entries.toList(), mapStyle, { it.label }, Modifier.align(Alignment.TopEnd).padding(12.dp).size(220.dp, 48.dp)) { mapStyle = it }
            }
            group == null && tab == "Places" -> LazyVerticalGrid(GridCells.Adaptive(156.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, bottom), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                for ((state, gs) in groups.groupBy { it.state }) {
                    item(key = "s$state", span = { GridItemSpan(maxLineSpan) }) { Text(state, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium) }
                    items(gs, key = { it.key }) { g ->
                        Column(Modifier.clip(MaterialTheme.shapes.medium).combinedClickable(onLongClick = { picked = picked + g.list.map { it.id } }) { openKey = g.key }) {
                            Thumb(vm, g.list[0], Modifier.fillMaxWidth().aspectRatio(1.15f).clip(MaterialTheme.shapes.medium))
                            Text(g.name, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${count(g.list.size)}, ${Words.date("d MMM", g.list[0].taken)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            else -> LazyVerticalGrid(GridCells.Adaptive(110.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(4.dp, 0.dp, 4.dp, bottom), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for ((day, rs) in shown.groupBy { day(it.taken) }) {
                    item(key = "d$day", span = { GridItemSpan(maxLineSpan) }) { Text(day, Modifier.padding(12.dp, 14.dp, 12.dp, 6.dp), style = MaterialTheme.typography.titleSmall) }
                    items(rs, key = { it.id }) { r ->
                        val on = r.id in picked
                        Box(Modifier.aspectRatio(1f).combinedClickable(onLongClick = { hold(r) }) { tap(r) }.semantics { selected = on }) {
                            Thumb(vm, r, Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)))
                            if (picked.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(24.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.secondary else Color(0x66000000)).border(1.5.dp, Color.White, CircleShape), Alignment.Center) {
                                if (on) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    cluster?.let { c -> ModalBottomSheet({ cluster = null }) {
        Text("${placeName(c[0])}: ${count(c.size)}", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleMedium)
        LazyVerticalGrid(GridCells.Adaptive(100.dp), Modifier.fillMaxWidth().padding(12.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(c, key = { it.id }) { r -> Thumb(vm, r, Modifier.aspectRatio(1f).clip(RoundedCornerShape(6.dp)).clickable { cluster = null; vm.open(Screen.Photo(r.id)) }) }
        }
    } }
    if (exporting) ModalBottomSheet({ exporting = false }) {
        Column(Modifier.padding(horizontal = 8.dp).navigationBarsPadding()) {
            Text("${tr("Download as")}: ${count(picked.size)}", Modifier.padding(horizontal = 14.dp), style = MaterialTheme.typography.titleLarge)
            Text(tr("Saved in Download/Phulwari, then ready to share."), Modifier.padding(horizontal = 14.dp, vertical = 2.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (k in ExportKind.entries) Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable {
                val ids = picked; exporting = false; picked = emptySet()
                val same = vm.photos.filter { it.id in ids }.map { it.work }.distinct().singleOrNull().orEmpty()
                vm.export(k, ids, (if (same.isBlank()) "" else Activities.name(same, Words.hi)).ifBlank { group?.name ?: tr("Photo report") }) { i -> runCatching { ctx.startActivity(Intent.createChooser(i, null)) } }
            }.padding(14.dp, 12.dp)) {
                Text(tr(k.label), style = MaterialTheme.typography.titleMedium); Text(tr(k.about), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (deleting) DeleteDialog(picked.size, { deleting = false }) { vm.delete(picked); picked = emptySet(); deleting = false }
}

fun count(n: Int) = photosWord(n)

@Composable fun DeleteDialog(n: Int, close: () -> Unit, go: () -> Unit) = AlertDialog(close, title = { Text(if (Words.hi) "${count(n)} हटाएँ?" else "Delete ${count(n)}?") },
    text = { Text(tr("This removes the photo from your phone's gallery too, along with the clean copy. It cannot be undone.")) },
    confirmButton = { TextButton(go) { Text(tr("Delete"), color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(close) { Text(tr("Keep")) } })

/** What is done today, what is left, and the month report. */
@Composable private fun TodayTab(vm: AppVm, bottom: androidx.compose.ui.unit.Dp) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    var months by remember { mutableStateOf(false) }
    val today = day(System.currentTimeMillis())
    val list = vm.photos.filter { !it.imported && day(it.taken) == today }
    val daily = vm.settings.daily
    val extra = list.map { it.work }.filter { it !in daily }.distinct()
    fun go(w: String) { vm.set { it.copy(work = w, present = "") }; vm.back() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = bottom), Arrangement.spacedBy(10.dp)) {
        Text(today, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleLarge)
        for (w in daily + extra) {
            val rs = list.filter { it.work == w }; val done = rs.isNotEmpty()
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(c.surfaceContainer).clickable { if (done) vm.open(Screen.Photo(rs[0].id)) else go(w) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(if (done) c.primary else c.surfaceVariant), Alignment.Center) {
                    Icon(if (done) Icons.Rounded.Check else workIcon(w), null, tint = if (done) c.onPrimary else c.onSurfaceVariant)
                }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(if (w.isBlank()) tr("Photo") else Activities.name(w, Words.hi), style = MaterialTheme.typography.titleMedium)
                    Text(if (done) "${Words.date("h:mm a", rs[0].taken)}, ${count(rs.size)}" + (rs[0].present.takeIf { it.isNotBlank() }?.let { ", ${tr("Present")} $it" } ?: "") else tr("Tap to take the photo"),
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
                if (done) Thumb(vm, rs[0], Modifier.size(56.dp).clip(MaterialTheme.shapes.small), 200) else Icon(Icons.Rounded.PhotoCamera, null, tint = c.secondary)
            }
        }
        if (vm.photos.isNotEmpty()) {
            Text(tr("Month report"), Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleLarge)
            Text(tr("A PDF with a summary table and one photo of each work a day."), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            Button({ months = true }, enabled = vm.progress == null) { Icon(Icons.Rounded.Download, null, Modifier.size(20.dp)); Text(tr("Month report"), Modifier.padding(start = 10.dp)) }
        }
    }
    if (months) AlertDialog({ months = false }, title = { Text(tr("Which month?")) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for (m in vm.months) {
                val rs = vm.photos.filter { me.khanamir.nishan.monthKey(it.taken) == m }
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { months = false; vm.monthReport(m) { i -> runCatching { ctx.startActivity(Intent.createChooser(i, null)) } } }.padding(8.dp, 14.dp), Arrangement.SpaceBetween) {
                    Text(Words.date("MMMM yyyy", rs[0].taken), style = MaterialTheme.typography.titleMedium); Text(count(rs.size), color = c.onSurfaceVariant)
                }
            }
        }
    }, confirmButton = { TextButton({ months = false }) { Text(tr("Cancel")) } })
}
