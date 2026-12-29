package com.lokagps.app.core

import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.LatLng
import com.lokagps.app.core.model.ReliabilityPrefs
import com.lokagps.app.core.storage.JsonFileStore
import com.lokagps.app.core.util.Geo
import com.lokagps.app.core.util.PolylineCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CoreUtilTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `polyline round trips precision 5 and 6`() {
        val points = listOf(
            LatLng(-6.1754, 106.8272),
            LatLng(-6.1801, 106.8303),
            LatLng(-6.2088, 106.8456),
            LatLng(-6.9175, 107.6191),
        )
        for (precision in listOf(5, 6)) {
            val encoded = PolylineCodec.encode(points, precision)
            val decoded = PolylineCodec.decode(encoded, precision)
            assertEquals(points.size, decoded.size)
            for (i in points.indices) {
                assertEquals(points[i].lat, decoded[i].lat, if (precision == 5) 1e-4 else 1e-5)
                assertEquals(points[i].lng, decoded[i].lng, if (precision == 5) 1e-4 else 1e-5)
            }
        }
    }

    @Test
    fun `polyline decodes standard example`() {
        // Google's documented example: (38.5,-120.2), (40.7,-120.95), (43.252,-126.453)
        val decoded = PolylineCodec.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@", 5)
        assertEquals(3, decoded.size)
        assertEquals(38.5, decoded[0].lat, 1e-5)
        assertEquals(-120.2, decoded[0].lng, 1e-5)
        assertEquals(43.252, decoded[2].lat, 1e-5)
        assertEquals(-126.453, decoded[2].lng, 1e-5)
    }

    @Test
    fun `empty polylines are handled`() {
        assertTrue(PolylineCodec.decode("").isEmpty())
        assertEquals("", PolylineCodec.encode(emptyList()))
    }

    @Test
    fun `geo haversine and bearing are reasonable`() {
        val monas = LatLng(-6.1754, 106.8272)
        val bundaranHi = LatLng(-6.1930, 106.8230)
        val distance = Geo.haversineMeters(monas, bundaranHi)
        assertTrue("distance was $distance", distance in 1900.0..2050.0)
        val bearing = Geo.bearingDegrees(monas, bundaranHi)
        assertTrue("bearing was $bearing", bearing in 180.0..200.0)
        assertEquals(0.0, Geo.haversineMeters(monas, monas), 1e-6)
        assertEquals(-10.0 + 360.0, Geo.normalizeBearing(-10.0), 1e-9)
        val mid = Geo.interpolate(monas, bundaranHi, 0.5)
        assertEquals((monas.lat + bundaranHi.lat) / 2, mid.lat, 1e-9)
        // Fraction is clamped to [0, 1].
        assertEquals(monas.lat, Geo.interpolate(monas, bundaranHi, -1.0).lat, 0.0)
        assertEquals(bundaranHi.lat, Geo.interpolate(monas, bundaranHi, 2.0).lat, 0.0)
    }

    @Test
    fun `json file store round trips and tolerates corruption`() {
        val file = File(tempFolder.root, "nested/prefs.json")
        val store = JsonFileStore(file, ReliabilityPrefs.serializer())
        assertNull(store.read())
        assertTrue(store.write(ReliabilityPrefs(autoResumeAfterReboot = false)))
        assertEquals(ReliabilityPrefs(autoResumeAfterReboot = false), store.read())
        file.writeText("{not json")
        assertNull(store.read())
        // A failed read must not crash, and a subsequent write recovers.
        assertTrue(store.write(ReliabilityPrefs(autoResumeAfterReboot = true)))
        assertNotNull(store.read())
        assertTrue(store.read()!!.autoResumeAfterReboot)
        store.delete()
        assertNull(store.read())
    }
}
