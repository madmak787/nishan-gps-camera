package me.khanamir.nishan.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.exifinterface.media.ExifInterface
import me.khanamir.nishan.BuildConfig
import me.khanamir.nishan.core.FolderBy
import me.khanamir.nishan.core.Folders
import me.khanamir.nishan.core.Record
import me.khanamir.nishan.core.Seal
import me.khanamir.nishan.render.Assets
import me.khanamir.nishan.render.Filters
import me.khanamir.nishan.render.StampRenderer
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min

/** The phone's own signing key. It lives in the secure hardware and never leaves it. */
object PhoneKey {
    private const val ALIAS = "nishan-seal"
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    @Synchronized fun public(): PublicKey {
        store().getCertificate(ALIAS)?.let { return it.publicKey }
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
            initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256).build())
        }.generateKeyPair()
        return store().getCertificate(ALIAS).publicKey
    }
    fun sign(b: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
        initSign(store().getKey(ALIAS, null) as PrivateKey); update(b); sign()
    }
}

class Pictures(private val ctx: Context, private val stamp: StampRenderer) {
    private val cr = ctx.contentResolver
    private val cleanDir = File(ctx.filesDir, "clean").apply { mkdirs() }

    companion object { const val MAX_SIDE = 4096 }

    /** Decodes, turns upright and limits the size so a 50 MP photo cannot run out of memory. */
    fun decode(jpeg: ByteArray, extraRotation: Int? = null, maxSide: Int = MAX_SIDE): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, o)
        if (o.outWidth <= 0) return null
        var sample = 1
        while (max(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val b = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val m = Matrix()
        if (extraRotation != null) m.postRotate(extraRotation.toFloat())
        else {
            val e = ExifInterface(ByteArrayInputStream(jpeg))
            if (e.isFlipped) m.postScale(-1f, 1f)
            m.postRotate(e.rotationDegrees.toFloat())
        }
        val k = min(1f, maxSide.toFloat() / max(b.width, b.height))
        m.postScale(k, k)
        return if (m.isIdentity) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true).also { if (it !== b) b.recycle() }
    }

    /** Centre crop to a short:long ratio, whichever way the phone was held. */
    fun crop(b: Bitmap, ratio: Float): Bitmap {
        val portrait = b.height >= b.width
        val r = if (portrait) ratio else 1 / ratio
        var w = b.width; var h = (w / r).toInt()
        if (h > b.height) { h = b.height; w = (h * r).toInt() }
        return if (w == b.width && h == b.height) b else Bitmap.createBitmap(b, (b.width - w) / 2, (b.height - h) / 2, w, h).also { if (it !== b) b.recycle() }
    }

    fun jpeg(b: Bitmap, q: Int = 93): ByteArray = ByteArrayOutputStream().use { b.compress(Bitmap.CompressFormat.JPEG, q, it); it.toByteArray() }

    fun render(clean: Bitmap, r: Record, a: Assets): Bitmap {
        val out = Bitmap.createBitmap(clean.width, clean.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(clean, 0f, 0f, Filters.paint(r.tune))
        Filters.hide(c, clean, r.hide, out.width.toFloat(), out.height.toFloat(), Filters.paint(r.tune))
        stamp.draw(c, out.width.toFloat(), out.height.toFloat(), r, r.style, a)
        return out
    }

    /** Clean photo in, stamped + tagged + sealed file in the gallery out. */
    fun save(clean: Bitmap, r0: Record, a: Assets, by: FolderBy, keepClean: Boolean, appendSuffix: String = ""): Record {
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(r0.taken))
        val out = render(clean, r0, a)
        val bytes = try { jpeg(out) } finally { out.recycle() }
        val stampTime = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(r0.taken))
        val tag = Folders.clean(r0.spot.ifBlank { r0.place.area }).replace(' ', '-').take(28)
        val name = listOf("PHL", stampTime, tag).filter { it.isNotBlank() }.joinToString("_") + appendSuffix + ".jpg"
        val folder = Folders.forPhoto(r0, by, day)
        var r = r0.copy(name = name, folder = folder, w = clean.width, h = clean.height)
        val sealed = seal(tagged(bytes, r), r)
        val uri = insert(name, folder, sealed, r.taken)
        try {
            if (keepClean && r.clean.isBlank()) {
                val f = File(cleanDir, "$stampTime.jpg"); f.writeBytes(jpeg(clean, 92)); r = r.copy(clean = f.name)
            }
        } catch (_: java.io.IOException) { /* Storage full: the stamped photo is safe, only re-editing is lost. */ }
        return r.copy(uri = uri.toString())
    }

    fun cleanFile(r: Record): File? = if (r.clean.isBlank()) null else File(cleanDir, r.clean).takeIf { it.exists() }
    fun cleanSize() = cleanDir.listFiles()?.sumOf { it.length() } ?: 0L

    private fun tagged(jpeg: ByteArray, r: Record): ByteArray {
        val f = File.createTempFile("tag", ".jpg", ctx.cacheDir)
        try {
            f.writeBytes(jpeg)
            ExifInterface(f).apply {
                val d = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(r.taken))
                val o = TimeZone.getDefault().getOffset(r.taken) / 60000
                val off = String.format(Locale.US, "%s%02d:%02d", if (o < 0) "-" else "+", Math.abs(o) / 60, Math.abs(o) % 60)
                setAttribute(ExifInterface.TAG_DATETIME, d); setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, d)
                setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, off); setAttribute(ExifInterface.TAG_OFFSET_TIME, off)
                if (!r.imported) { setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER); setAttribute(ExifInterface.TAG_MODEL, Build.MODEL) }
                setAttribute(ExifInterface.TAG_SOFTWARE, "Phulwari ${BuildConfig.VERSION_NAME}")
                setAttribute(ExifInterface.TAG_ORIENTATION, "1")
                if (r.hasFix) {
                    setLatLong(r.lat!!, r.lon!!)
                    r.alt?.let { setAltitude(it) }
                    r.acc?.let { setAttribute(ExifInterface.TAG_GPS_H_POSITIONING_ERROR, "${(it * 100).toLong()}/100") }
                    r.bearing?.let {
                        setAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION, "${(it * 100).toLong()}/100")
                        setAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION_REF, "T")
                    }
                }
                saveAttributes()
            }
            return f.readBytes()
        } finally { f.delete() }
    }

    private fun seal(jpeg: ByteArray, r: Record): ByteArray {
        // An imported picture was not taken by this app, so the app must not vouch for it.
        if (r.imported) return jpeg
        val facts = JSONObject().put("taken", r.taken).put("time", r.timeSource.name).put("mock", r.mock)
            .put("lat", r.lat ?: JSONObject.NULL).put("lon", r.lon ?: JSONObject.NULL).put("acc", r.acc?.toDouble() ?: JSONObject.NULL)
            .put("place", listOf(r.spot, r.place.title).filter { it.isNotBlank() }.joinToString(", "))
            .put("work", r.work).put("filter", r.tune.filter).put("edited", r.edited).put("phone", "${Build.MANUFACTURER} ${Build.MODEL}")
        return runCatching { Seal.add(jpeg, facts, PhoneKey.public(), PhoneKey::sign) }.getOrDefault(jpeg)
    }

    private fun insert(name: String, folder: String, bytes: ByteArray, taken: Long): Uri {
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/$folder"); put(MediaStore.Images.Media.DATE_TAKEN, taken)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val col = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = cr.insert(col, v) ?: error("The gallery did not accept the photo")
        try {
            (cr.openOutputStream(uri) ?: error("Could not write the photo")).use { it.write(bytes) }
            cr.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) { runCatching { cr.delete(uri, null, null) }; throw e }
        return uri
    }

    fun read(uri: Uri): ByteArray? = runCatching { cr.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
    fun exists(r: Record): Boolean = runCatching { cr.openFileDescriptor(Uri.parse(r.uri), "r")?.use { true } ?: false }.getOrDefault(false)

    /** Removes the gallery file. With `all`, the clean copy too. */
    fun delete(r: Record, all: Boolean) {
        runCatching { cr.delete(Uri.parse(r.uri), null, null) }
        if (all) cleanFile(r)?.delete()
    }

    fun thumb(r: Record, size: Int): Bitmap? = runCatching {
        cr.loadThumbnail(Uri.parse(r.uri), android.util.Size(size, size), null)
    }.getOrNull()

    fun large(r: Record, maxSide: Int): Bitmap? = read(Uri.parse(r.uri))?.let { decode(it, maxSide = maxSide) }
}
