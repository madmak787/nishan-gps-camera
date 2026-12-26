package me.khanamir.nishan.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Address
import android.location.Geocoder
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.khanamir.nishan.core.Fix
import me.khanamir.nishan.core.Lang
import me.khanamir.nishan.core.Place
import me.khanamir.nishan.core.TimeSource
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs

class Locator(private val ctx: Context) : LocationListener, SensorEventListener {
    private val lm = ctx.getSystemService(LocationManager::class.java)
    private val sm = ctx.getSystemService(SensorManager::class.java)
    var fix by mutableStateOf<Fix?>(null); private set
    var bearing by mutableStateOf<Float?>(null); private set
    var roll by mutableFloatStateOf(0f); private set
    var enabled by mutableStateOf(true); private set
    private var best: Location? = null
    private var satOffset: Long? = null

    enum class Permission { NONE, ROUGH, PRECISE }
    var permission by mutableStateOf(Permission.NONE); private set
    /** Satellites the phone can hear, and how many it uses. For the help screen. */
    var heard by mutableIntStateOf(0); private set
    var used by mutableIntStateOf(0); private set
    private var since = 0L
    /** Seconds spent searching without a position. */
    val waiting: Int get() = if (since == 0L || current() != null) 0 else ((SystemClock.elapsedRealtime() - since) / 1000).toInt()

    // Google's location service combines Wi-Fi, mobile towers and GPS, so it works indoors.
    // Plain Android providers run beside it, for satellite time and for phones without Google services.
    val google = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(ctx) == ConnectionResult.SUCCESS
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(ctx) }
    private val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L).setMinUpdateIntervalMillis(500L).setWaitForAccurateLocation(false).build()
    private val fusedCallback = object : LocationCallback() {
        override fun onLocationResult(r: LocationResult) { r.locations.forEach(::offer) }
    }
    private val sky = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(s: GnssStatus) { heard = s.satelliteCount; used = (0 until s.satelliteCount).count { s.usedInFix(it) } }
    }

    /** Re-reads the location switch and permission. True when something changed and updates must restart. */
    fun changed(): Boolean {
        fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        val e = runCatching { lm.isLocationEnabled }.getOrDefault(false)
        val p = if (has(Manifest.permission.ACCESS_FINE_LOCATION)) Permission.PRECISE else if (has(Manifest.permission.ACCESS_COARSE_LOCATION)) Permission.ROUGH else Permission.NONE
        val diff = e != enabled || p != permission
        enabled = e; permission = p
        return diff
    }

    /**
     * Asks Google whether the phone's settings allow a good position.
     * Returns the system "turn on location" prompt to show, or null when nothing is needed or it cannot be offered.
     */
    suspend fun prompt(): IntentSenderRequest? = if (!google) null else suspendCancellableCoroutine { k ->
        val ask = LocationSettingsRequest.Builder().addLocationRequest(request).setAlwaysShow(true).build()
        LocationServices.getSettingsClient(ctx).checkLocationSettings(ask)
            .addOnSuccessListener { if (k.isActive) k.resume(null) }
            .addOnFailureListener { e -> if (k.isActive) k.resume((e as? ResolvableApiException)?.let { IntentSenderRequest.Builder(it.resolution).build() }) }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        changed()
        if (permission != Permission.NONE) {
            if (since == 0L) since = SystemClock.elapsedRealtime()
            if (google) runCatching {
                fused.lastLocation.addOnSuccessListener { it?.let(::offer) }
                fused.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())
                    .addOnFailureListener { android.util.Log.w("Phulwari", "Google location: $it") }
            }
            if (permission == Permission.PRECISE) runCatching { lm.unregisterGnssStatusCallback(sky); lm.registerGnssStatusCallback(sky, Handler(Looper.getMainLooper())) }
        }
        val have = runCatching { lm.allProviders }.getOrDefault(emptyList())
        val want = buildList {
            add(LocationManager.GPS_PROVIDER); add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
        }.filter { it in have }
        // Separate, so that one refusal cannot stop the updates.
        for (p in want) {
            runCatching { lm.getLastKnownLocation(p)?.let(::offer) }
            runCatching { lm.requestLocationUpdates(p, 1000L, 0f, this, Looper.getMainLooper()) }.onFailure { android.util.Log.w("Phulwari", "$p: $it") }
        }
        sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }
    fun stop() {
        since = 0L
        if (google) runCatching { fused.removeLocationUpdates(fusedCallback) }
        runCatching { lm.unregisterGnssStatusCallback(sky) }
        runCatching { lm.removeUpdates(this) }; sm.unregisterListener(this)
    }

    override fun onLocationChanged(l: Location) = offer(l)
    override fun onProviderEnabled(p: String) { enabled = lm.isLocationEnabled }
    override fun onProviderDisabled(p: String) { enabled = lm.isLocationEnabled }

    private fun age(l: Location) = (SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000

    private fun offer(l: Location) {
        if (l.provider == LocationManager.GPS_PROVIDER && age(l) < 60_000)
            satOffset = l.time + age(l) - System.currentTimeMillis()
        if (age(l) > 120_000) return
        val b = best
        // Prefer accuracy, but let a reading go stale: after 12 s a new one wins unless it is far worse.
        val take = b == null || age(b) > 30_000 || l.accuracy <= b.accuracy || (age(b) > 12_000 && l.accuracy < b.accuracy * 3) ||
            (l.distanceTo(b) > l.accuracy + b.accuracy && l.accuracy < 60)
        if (take) {
            best = l
            fix = Fix(l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else 999f, if (l.hasAltitude()) l.altitude else null,
                l.time, if (Build.VERSION.SDK_INT >= 31) l.isMock else @Suppress("DEPRECATION") l.isFromMockProvider)
        }
    }
    /** Position for a photo taken now. Null if the last reading is too old to be honest about. */
    fun current(): Fix? = best?.let { if (age(it) < 90_000) fix else null }

    /** Real time: network clock, else satellites, else the phone's own clock. */
    fun now(): Pair<Long, TimeSource> {
        if (Build.VERSION.SDK_INT >= 33) runCatching { return SystemClock.currentNetworkTimeClock().millis() to TimeSource.NETWORK }
        satOffset?.let { return System.currentTimeMillis() + it to TimeSource.SATELLITE }
        return System.currentTimeMillis() to TimeSource.PHONE
    }

    private val rot = FloatArray(9); private val map = FloatArray(9); private val ang = FloatArray(3)
    private var fx = 0f; private var fy = 0f; private var last = 0L
    override fun onSensorChanged(e: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rot, e.values)
        // Direction of the back camera is -Z of the phone. rot rows: east, north, up.
        val east = -rot[2]; val north = -rot[5]
        fx = fx * .85f + east * .15f; fy = fy * .85f + north * .15f
        SensorManager.remapCoordinateSystem(rot, SensorManager.AXIS_X, SensorManager.AXIS_Z, map)
        SensorManager.getOrientation(map, ang)
        val t = SystemClock.elapsedRealtime()
        if (t - last < 120) return
        last = t
        roll = Math.toDegrees(ang[2].toDouble()).toFloat()
        // Pointing nearly straight down or up has no compass direction.
        bearing = if (fx * fx + fy * fy < .04f) null else {
            val dec = fix?.let { GeomagneticField(it.lat.toFloat(), it.lon.toFloat(), (it.alt ?: 0.0).toFloat(), System.currentTimeMillis()).declination } ?: 0f
            ((Math.toDegrees(kotlin.math.atan2(fx, fy).toDouble()) + dec + 360) % 360).toFloat()
        }
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit

    suspend fun place(lat: Double, lon: Double, lang: Lang, tries: Int = 1): Place? {
        repeat(tries) { i ->
            lookUp(lat, lon, lang)?.let { return it }
            if (i < tries - 1) kotlinx.coroutines.delay(1500)
        }
        return null
    }
    private suspend fun lookUp(lat: Double, lon: Double, lang: Lang): Place? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        val g = Geocoder(ctx, Locale(lang.tag, "IN"))
        val a: Address? = withTimeoutOrNull(12_000) {
            if (Build.VERSION.SDK_INT >= 33) suspendCancellableCoroutine { k ->
                g.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(l: MutableList<Address>) { if (k.isActive) k.resume(l.firstOrNull()) }
                    override fun onError(m: String?) { android.util.Log.w("Phulwari", "address: $m"); if (k.isActive) k.resume(null) }
                })
            } else @Suppress("DEPRECATION") runCatching { g.getFromLocation(lat, lon, 1)?.firstOrNull() }.getOrNull()
        }
        a?.let {
            Place(
                address = (0..it.maxAddressLineIndex).joinToString(", ") { i -> it.getAddressLine(i) ?: "" },
                area = it.locality ?: it.subLocality ?: it.subAdminArea ?: "",
                city = it.subAdminArea ?: it.locality ?: "",
                state = it.adminArea ?: "", country = it.countryName ?: "",
                cc = it.countryCode ?: "", pin = it.postalCode ?: "")
        }
    }
}

fun near(a: Fix, lat: Double, lon: Double, m: Double) = abs(a.lat - lat) < 1 && me.khanamir.nishan.core.Geo.distance(a.lat, a.lon, lat, lon) < m
