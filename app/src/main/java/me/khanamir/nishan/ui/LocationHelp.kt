package me.khanamir.nishan.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.khanamir.nishan.AppVm
import me.khanamir.nishan.core.CoordFmt
import me.khanamir.nishan.core.Geo
import me.khanamir.nishan.core.Record
import me.khanamir.nishan.core.tr
import me.khanamir.nishan.data.Locator

/** Shows each thing a position depends on, and offers to fix the first one that is missing. */
@Composable fun LocationHelp(vm: AppVm, r: Record, close: () -> Unit) {
    val ctx = LocalContext.current
    val l = vm.locator
    val scope = rememberCoroutineScope()
    fun settings(action: String, uri: Uri? = null) = runCatching { ctx.startActivity(Intent(action, uri)) }
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { vm.restartLive(); if (it.resultCode == android.app.Activity.RESULT_OK) close() }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        if (got[Manifest.permission.ACCESS_FINE_LOCATION] == true) { vm.restartLive(); if (l.enabled) close() }
        // Android no longer shows the question after two refusals, so go to the app's own settings.
        else settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
    }
    val precise = l.permission == Locator.Permission.PRECISE

    AlertDialog(close, title = { Text(tr("Location")) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            Line("Permission", when (l.permission) { Locator.Permission.PRECISE -> "Precise"; Locator.Permission.ROUGH -> "Only approximate"; else -> "Not allowed" }, precise)
            Line("Location switch", if (l.enabled) "On" else "Off", l.enabled)
            Line("Google location", if (l.google) "Available" else "Not on this phone", l.google)
            Line("Satellites", "${l.used} / ${l.heard}", true)
            Line("Position now", if (r.hasFix) Geo.format(r.lat!!, r.lon!!, CoordFmt.DECIMAL) + "  ±${r.acc?.toInt()} m" else "Not found yet", r.hasFix)
            if (precise && l.enabled && !r.hasFix) Text(tr("Indoors, stand near a window or step outside for a minute. Keep Wi-Fi switched on, even if it is not connected."), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }, confirmButton = {
        when {
            !precise -> TextButton({ allow.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }) { Text(tr("Allow")) }
            else -> TextButton({
                scope.launch {
                    val p = l.prompt()
                    if (p != null) runCatching { turnOn.launch(p) }.onFailure { settings(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }
                    else if (!l.enabled) settings(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    else { vm.restartLive(); close() }
                }
            }) { Text(tr(if (l.enabled) "Search again" else "Turn on")) }
        }
    }, dismissButton = { TextButton(close) { Text(tr("Close")) } })
}

@Composable private fun Line(k: String, v: String, ok: Boolean) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    Text(tr(k), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    Text(tr(v), Modifier.weight(1.2f), color = if (ok) MaterialTheme.colorScheme.onSurface else Cam.warn, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
}
