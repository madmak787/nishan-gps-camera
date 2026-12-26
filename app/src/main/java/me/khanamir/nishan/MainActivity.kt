package me.khanamir.nishan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import me.khanamir.nishan.core.Lang
import me.khanamir.nishan.core.Words
import me.khanamir.nishan.core.tr
import me.khanamir.nishan.ui.Cam
import me.khanamir.nishan.ui.CentreFields
import me.khanamir.nishan.ui.CameraScreen
import me.khanamir.nishan.ui.CheckScreen
import me.khanamir.nishan.ui.EditScreen
import me.khanamir.nishan.ui.LibraryScreen
import me.khanamir.nishan.ui.NishanTheme
import me.khanamir.nishan.ui.PhotoScreen
import me.khanamir.nishan.ui.SettingsScreen
import me.khanamir.nishan.ui.StampEditorScreen

class MainActivity : ComponentActivity() {
    private val vm: AppVm by viewModels()
    /** Volume keys act as the shutter while the camera is open. */
    private var volumeShots by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.auto(0, 0), navigationBarStyle = SystemBarStyle.auto(0, 0))
        setContent { Root(vm, volumeShots) }
    }
    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        if ((code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_UP) && vm.screen == Screen.Camera && vm.settings.setup) {
            if (e.repeatCount == 0) volumeShots++
            return true
        }
        return super.onKeyDown(code, e)
    }
}

@Composable private fun Root(vm: AppVm, volume: Int) {
    val ctx = LocalContext.current
    fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    fun loc() = has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION)
    var cam by remember { mutableStateOf(has(Manifest.permission.CAMERA)) }
    var gps by remember { mutableStateOf(loc()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        cam = has(Manifest.permission.CAMERA); gps = loc()
        if (gps) vm.startLive()
        vm.sweep()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.stopLive() }
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { if (gps) vm.restartLive() }
    LaunchedEffect(gps, vm.settings.setup) {
        if (gps && vm.settings.setup && !vm.offeredLocation) { vm.offeredLocation = true; vm.locator.prompt()?.let { runCatching { turnOn.launch(it) } } }
    }
    BackHandler(vm.stack.size > 1) { vm.back() }
    val asking = !cam || (!gps && !vm.settings.seen)
    val darkUi = asking || vm.settings.setup && vm.screen.let { it == Screen.Camera } || vm.screen is Screen.Photo || vm.screen is Screen.Edit || isSystemInDarkTheme()
    val view = LocalView.current
    LaunchedEffect(darkUi) {
        WindowCompat.getInsetsController((ctx as ComponentActivity).window, view).run { isAppearanceLightStatusBars = !darkUi; isAppearanceLightNavigationBars = !darkUi }
    }

    NishanTheme(darkUi) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            if (!asking && !vm.settings.setup) Setup(vm)
            else if (asking) Welcome(vm) { cam = has(Manifest.permission.CAMERA); gps = loc(); if (gps) vm.startLive() }
            else when (val s = vm.screen) {
                Screen.Camera -> CameraScreen(vm, volume)
                Screen.Library -> LibraryScreen(vm)
                Screen.StampEditor -> StampEditorScreen(vm)
                Screen.Settings -> SettingsScreen(vm)
                Screen.Check -> CheckScreen(vm)
                is Screen.Photo -> PhotoScreen(vm, s.id)
                is Screen.Edit -> EditScreen(vm, s.id)
            }
            val say = vm.progress ?: vm.message
            LaunchedEffect(vm.message) { if (vm.message != null) { delay(4200); vm.message = null } }
            if (say != null) Surface(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 96.dp),
                color = Color(0xFF13262C), contentColor = Color(0xFFF1F5F3), shape = MaterialTheme.shapes.medium, shadowElevation = 6.dp) {
                Text(say, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    } }
}

@Composable private fun Welcome(vm: AppVm, refresh: () -> Unit) {
    val ctx = LocalContext.current
    var asked by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { asked = true; vm.set { it.copy(seen = true) }; refresh() }
    Column(Modifier.fillMaxSize().background(Cam.bg).systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        LanguagePick(vm)
        Spacer(Modifier.height(36.dp))
        Text(if (Words.hi) "फुलवारी" else "Phulwari", style = MaterialTheme.typography.headlineMedium, color = Cam.text)
        Text(tr("Photos that say where and when."), style = MaterialTheme.typography.bodyLarge, color = Cam.dim)
        Spacer(Modifier.height(36.dp))
        Why(Icons.Rounded.PhotoCamera, tr("Camera"), tr("To take the photo."))
        Why(Icons.Rounded.LocationOn, tr("Precise location"), tr("To stamp the address, map and coordinates. Used only while the app is open."))
        Why(Icons.Rounded.VerifiedUser, tr("No account, no ads"), tr("Photos stay on your phone. The internet is used only for the map, address and weather."))
        Spacer(Modifier.height(28.dp))
        Button({
            ask.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }, Modifier.fillMaxWidth().height(54.dp), colors = ButtonDefaults.buttonColors(containerColor = Cam.orange, contentColor = Color(0xFF1C0A02))) {
            Text(tr("Allow and start"), style = MaterialTheme.typography.titleMedium)
        }
        if (asked) {
            Spacer(Modifier.height(16.dp))
            Text(tr("The camera is still blocked. If Android does not ask again, allow it in the app's settings."), style = MaterialTheme.typography.bodyMedium, color = Cam.warn)
            androidx.compose.material3.TextButton({ ctx.startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))) }) { Text(tr("Open app settings"), color = Cam.text) }
        }
    }
}

@Composable private fun Why(i: ImageVector, t: String, d: String) = Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.Start) {
    Icon(i, null, Modifier.size(26.dp), tint = Cam.orange); Spacer(Modifier.width(16.dp))
    Column { Text(t, style = MaterialTheme.typography.titleMedium, color = Cam.text); Text(d, style = MaterialTheme.typography.bodyMedium, color = Cam.dim) }
}

@Composable private fun LanguagePick(vm: AppVm) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    for ((hi, name) in listOf(true to "हिन्दी", false to "English")) Text(name, Modifier.background(if (Words.hi == hi) Cam.text else Cam.panel, MaterialTheme.shapes.small)
        .clickable { vm.set { it.copy(hindi = hi, style = it.style.copy(lang = if (hi) Lang.HI else Lang.EN)) } }.padding(horizontal = 18.dp, vertical = 11.dp), color = if (Words.hi == hi) Cam.bg else Cam.text, style = MaterialTheme.typography.labelLarge)
}

@Composable private fun Setup(vm: AppVm) = Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
    Text(tr("Your centre"), Modifier.padding(top = 28.dp), style = MaterialTheme.typography.headlineMedium)
    Text(tr("This goes on every photo and report. You can change it later."), Modifier.padding(top = 4.dp, bottom = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    CentreFields(vm, Modifier.fillMaxWidth())
    val any = vm.settings.run { centre.isNotBlank() || code.isNotBlank() || person.isNotBlank() }
    Button({ vm.set { it.copy(setup = true) } }, Modifier.fillMaxWidth().padding(top = 24.dp).height(54.dp)) { Text(if (any) tr("Continue") else tr("Fill later"), style = MaterialTheme.typography.titleMedium) }
    Text(tr("This is not a government app and does not send anything to Poshan Tracker."), Modifier.padding(top = 20.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
