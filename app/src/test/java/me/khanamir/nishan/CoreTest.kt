package me.khanamir.nishan

import me.khanamir.nishan.core.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature

class CoreTest {
    @Test fun plusCodes() { // vectors from the Open Location Code test data
        assertEquals("7FG49QCJ+2VG", Geo.plusCode(20.3700625, 2.7821875))
        assertEquals("8FVC2222+22G", Geo.plusCode(47.0000625, 8.0000625))
        assertEquals("4VCPPQGP+Q9", Geo.plusCode(-41.2730625, 174.7859375).take(11))
        assertTrue(Geo.plusCode(90.0, 1.0).startsWith("CFX3X2X2+"))
    }
    @Test fun dms() {
        assertEquals("26°51'38.2\"N  80°54'56.2\"E", Geo.format(26.8606, 80.9156, CoordFmt.DMS))
        assertEquals("1°00'00.0\"S  0°00'00.0\"E", Geo.format(-0.99999999, 0.0, CoordFmt.DMS))
    }
    @Test fun compass() { assertEquals("0° N", Geo.compass(359.7f)); assertEquals("90° E", Geo.compass(90f)); assertEquals("225° SW", Geo.compass(-135f)) }
    @Test fun mercatorRoundTrip() {
        for ((a, o) in listOf(26.86 to 80.91, -33.8 to 151.2, 0.0 to 0.0)) {
            assertEquals(a, Geo.latOf(Geo.tileY(a, 17.0), 17.0), 1e-7); assertEquals(o, Geo.lonOf(Geo.tileX(o, 17.0), 17.0), 1e-7)
        }
        assertEquals(111195.0, Geo.distance(0.0, 0.0, 1.0, 0.0), 5.0)
    }
    @Test fun folders() {
        val r = Record(lat = 26.0, lon = 80.0, place = Place(area = "Hazrat: ganj/", state = "Uttar Pradesh"), spot = "मेडिकल स्टोर")
        assertEquals("Phulwari/Uttar Pradesh/Hazrat ganj/मेडिकल स्टोर", Folders.forPhoto(r, FolderBy.PLACE, "2026-12-26"))
        assertEquals("Phulwari/Uttar Pradesh/Hazrat ganj/मेडिकल स्टोर/2026-12-26", Folders.forPhoto(r, FolderBy.PLACE_DATE, "2026-12-26"))
        assertEquals("Phulwari/Uttar Pradesh/Hazrat ganj/मेडिकल स्टोर/गर्म पका भोजन", Folders.forPhoto(r.copy(work = "hcm"), FolderBy.PLACE_WORK, ""))
        assertEquals("Phulwari/Uttar Pradesh/Hazrat ganj/मेडिकल स्टोर/बैठक प्रशिक्षण", Folders.forPhoto(r.copy(work = "meeting"), FolderBy.PLACE_WORK, ""))
        assertEquals("Phulwari/Address pending", Folders.forPhoto(Record(lat = 1.0, lon = 1.0), FolderBy.PLACE, ""))
        assertEquals("Phulwari/No location", Folders.forPhoto(Record(), FolderBy.PLACE, ""))
        assertEquals("Phulwari/x", Folders.forPhoto(Record(lat = 1.0, lon = 1.0, place = Place(area = "../x")), FolderBy.PLACE, ""))
    }
    @Test fun recordRoundTrip() {
        val r = Record(id = 7, uri = "u", name = "n", clean = "c", taken = 5, lat = 1.25, lon = 2.5, acc = 3.5f, alt = null, bearing = 90f, place = Place("a", "b", "c", "d", "e", "IN", "1"),
            work = "hcm", present = "18", centre = "क", code = "12", spot = "s", note = "n", person = "me", temp = "20°C", aqi = "88", timeSource = TimeSource.SATELLITE, mock = true, edited = true,
            tune = Tune("mono", .1f, .2f, .3f, .4f), style = StampStyle(Template.TICKET, lang = Lang.HI, qr = true, scale = 1.2f), hide = listOf(Hide(.5f, .25f, .125f)), folder = "f", w = 3, h = 4)
        val b = Record.of(7, JSONObject(r.json().toString())); assertEquals(r, b)
    }
    @Test fun seal() {
        val k = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val sign = { b: ByteArray -> Signature.getInstance("SHA256withECDSA").run { initSign(k.private); update(b); sign() } }
        // SOI, APP1 (6 bytes), DQT (5 bytes), SOS + data, EOI
        val jpg = byteArrayOf(-1, -40, -1, -31, 0, 6, 1, 2, 3, 4, -1, -37, 0, 5, 9, 9, 9, -1, -38, 0, 3, 7, 50, 51, 52, -1, -39)
        val f = Seal.add(jpg, JSONObject().put("lat", 1.5), k.public, sign)
        assertEquals(Seal.State.INTACT, Seal.check(f, k.public).state); assertTrue(Seal.check(f, k.public).thisPhone)
        assertEquals(1.5, Seal.check(f, null).info!!.getDouble("lat"), 0.0)
        assertEquals("picture change is caught", Seal.State.CHANGED, Seal.check(f.clone().also { it[23] = 0 }, k.public).state)
        assertEquals("table change is caught", Seal.State.CHANGED, Seal.check(f.clone().also { it[15] = 0 }, k.public).state)
        assertEquals("blanked EXIF is tolerated", Seal.State.INTACT, Seal.check(f.clone().also { it[7] = 0 }, k.public).state)
        assertEquals(Seal.State.NONE, Seal.check(jpg, k.public).state)
        val s = String(f, Charsets.ISO_8859_1); val at = s.indexOf("\"p\":\"") + 9
        assertEquals("forged facts are caught", Seal.State.CHANGED, Seal.check(f.clone().also { it[at] = if (it[at] == 'A'.code.toByte()) 'B'.code.toByte() else 'A'.code.toByte() }, k.public).state)
        assertEquals(Seal.State.NONE, Seal.check(ByteArray(0), null).state)
    }
    @Test fun everyWordHasHindi() {
        val words = Template.entries.map { it.label } + MapStyle.entries.map { it.label } + CoordFmt.entries.map { it.label } + TimeSource.entries.map { it.label } + FolderBy.entries.map { it.label } +
            me.khanamir.nishan.data.ExportKind.entries.flatMap { listOf(it.label, it.about) }
        assertEquals(emptyList<String>(), words.filter { it !in Words.dict })
        assertEquals(Activities.all.size, Activities.all.map { it.id }.distinct().size)
    }
}
