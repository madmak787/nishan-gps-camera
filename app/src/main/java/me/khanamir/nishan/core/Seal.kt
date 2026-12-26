package me.khanamir.nishan.core

import org.json.JSONObject
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * A seal is a signed note added after the end of the JPEG. It holds the time, position and a SHA-256 of the
 * picture data, so changing the picture or the signed facts breaks it. Image viewers ignore bytes after the
 * JPEG end marker. Metadata blocks (EXIF, XMP) are left out of the hash because Android blanks the GPS tags
 * when another app opens a photo, which would look like tampering. The position is signed in the note instead.
 */
object Seal {
    private val HEAD = "\nPHULWARI-SEAL-1\n".toByteArray(Charsets.US_ASCII)
    private val TAIL = "PHULWARI-END".toByteArray(Charsets.US_ASCII)

    data class Result(
        val state: State, val info: JSONObject? = null, val thisPhone: Boolean = false,
    )
    enum class State { INTACT, CHANGED, NONE }

    /** SHA-256 of the JPEG without its APPn and comment blocks. */
    fun sha256(b: ByteArray, len: Int = b.size): String {
        val md = MessageDigest.getInstance("SHA-256")
        var i = 0
        if (len > 4 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()) {
            md.update(b, 0, 2); i = 2
            while (i + 4 <= len && b[i] == 0xFF.toByte()) {
                val m = b[i + 1].toInt() and 255
                if (m == 0xDA) break // picture data starts here: hash everything that is left
                val n = 2 + (((b[i + 2].toInt() and 255) shl 8) or (b[i + 3].toInt() and 255))
                if (i + n > len) break
                if (m !in 0xE0..0xEF && m != 0xFE) md.update(b, i, n)
                i += n
            }
        }
        md.update(b, i, len - i)
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun add(jpeg: ByteArray, facts: JSONObject, pub: PublicKey, sign: (ByteArray) -> ByteArray): ByteArray {
        val payload = JSONObject(facts.toString()).put("sha256", sha256(jpeg)).toString().toByteArray(Charsets.UTF_8)
        val body = JSONObject().put("p", b64(payload)).put("k", b64(pub.encoded)).put("s", b64(sign(payload)))
            .toString().toByteArray(Charsets.US_ASCII)
        val len = byteArrayOf((body.size ushr 24).toByte(), (body.size ushr 16).toByte(), (body.size ushr 8).toByte(), body.size.toByte())
        return jpeg + HEAD + body + len + TAIL
    }

    fun check(f: ByteArray, own: PublicKey?): Result {
        val end = f.size - TAIL.size
        val none = Result(State.NONE)
        if (end < HEAD.size + 4 || !f.copyOfRange(end, f.size).contentEquals(TAIL)) return none
        val n = ((f[end - 4].toInt() and 255) shl 24) or ((f[end - 3].toInt() and 255) shl 16) or
            ((f[end - 2].toInt() and 255) shl 8) or (f[end - 1].toInt() and 255)
        val bodyAt = end - 4 - n
        val headAt = bodyAt - HEAD.size
        if (n <= 0 || headAt < 0 || !f.copyOfRange(headAt, bodyAt).contentEquals(HEAD)) return none
        return try {
            val j = JSONObject(String(f, bodyAt, n, Charsets.US_ASCII))
            val payload = Base64.getDecoder().decode(j.getString("p"))
            val keyBytes = Base64.getDecoder().decode(j.getString("k"))
            val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(keyBytes))
            val sigOk = Signature.getInstance("SHA256withECDSA").run {
                initVerify(key); update(payload); verify(Base64.getDecoder().decode(j.getString("s")))
            }
            val info = JSONObject(String(payload, Charsets.UTF_8))
            val ok = sigOk && info.optString("sha256") == sha256(f, headAt)
            Result(if (ok) State.INTACT else State.CHANGED, if (sigOk) info else null, own != null && own.encoded.contentEquals(keyBytes))
        } catch (_: Exception) {
            Result(State.CHANGED)
        }
    }

    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
}
