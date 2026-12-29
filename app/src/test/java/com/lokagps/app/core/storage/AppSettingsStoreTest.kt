package com.lokagps.app.core.storage

import com.lokagps.app.core.model.AppSettings
import com.lokagps.app.core.model.SheetHeight
import com.lokagps.app.core.model.TravelProfile
import com.lokagps.app.core.model.TripMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class AppSettingsStoreTest {

    @Test
    fun normalizedClampsRealismSpeedAndRoundCount() {
        val high = AppSettings(
            realismPercent = 99,
            defaultSpeedKmh = 500.0,
            defaultRoundCount = 500,
        ).normalized()
        assertEquals(50, high.realismPercent)
        assertEquals(150.0, high.defaultSpeedKmh, 0.0)
        assertEquals(99, high.defaultRoundCount)

        val low = AppSettings(
            realismPercent = -10,
            defaultSpeedKmh = -5.0,
            defaultRoundCount = 0,
        ).normalized()
        assertEquals(1, low.realismPercent)
        assertEquals(0.0, low.defaultSpeedKmh, 0.0)
        assertEquals(1, low.defaultRoundCount)

        val defaults = AppSettings()
        assertEquals(defaults, defaults.normalized())
    }

    @Test
    fun jsonFileStoreRoundTripsAppSettings() {
        val dir = Files.createTempDirectory("lokagps-settings-test").toFile()
        try {
            val file = File(dir, "app_settings.json")
            val store = JsonFileStore(file, AppSettings.serializer())
            assertFalse(store.exists())
            assertNull(store.read())

            val custom = AppSettings(
                realismPercent = 17,
                defaultSpeedKmh = 27.5,
                defaultTripMode = TripMode.ROUNDTRIP,
                defaultRoundCount = 4,
                defaultProfile = TravelProfile.WALKING,
                defaultEnhanceRealism = true,
                defaultHoldAtEnd = true,
                autoResumeAfterReboot = false,
                sheetHeight = SheetHeight.HALF,
            )
            assertTrue(store.write(custom))
            assertTrue(store.exists())
            assertEquals(custom, store.read())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun corruptJsonFallsBackToNull() {
        val dir = Files.createTempDirectory("lokagps-settings-corrupt").toFile()
        try {
            val file = File(dir, "app_settings.json")
            file.writeText("{not valid json")
            val store = JsonFileStore(file, AppSettings.serializer())
            assertNull(store.read())
        } finally {
            dir.deleteRecursively()
        }
    }
}
