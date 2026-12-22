package com.attbot.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.attbot.data.local.datastore.DataStoreSettingsRepository
import com.attbot.domain.model.ThemeMode
import com.attbot.domain.model.UserSettings
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataStoreSettingsRepositoryTest {

    private lateinit var tempDir: File
    private lateinit var scope: CoroutineScope
    private lateinit var repository: DataStoreSettingsRepository

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("attbot-settings-test").toFile()
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
            File(tempDir, "settings.preferences_pb")
        }
        repository = DataStoreSettingsRepository(dataStore)
    }

    @After
    fun tearDown() {
        scope.cancel()
        tempDir.deleteRecursively()
    }

    @Test
    fun `emits defaults before anything is written`() = runBlocking {
        val defaults = repository.settings.first()
        assertEquals(UserSettings(), defaults)
        assertEquals(false, defaults.onboardingCompleted)
        assertNull(defaults.activeSemesterId)
        assertNull(defaults.selectedStateCode)
        assertEquals(ThemeMode.SYSTEM, defaults.themeMode)
    }

    @Test
    fun `updateSettings persists every field across reads`() = runBlocking {
        val updated = repository.updateSettings { settings ->
            settings.copy(
                onboardingCompleted = true,
                activeSemesterId = 42L,
                selectedStateCode = "KA",
                morningReminderEnabled = false,
                morningReminderMinuteOfDay = 7 * 60 + 15,
                eveningReminderEnabled = false,
                eveningReminderMinuteOfDay = 20 * 60,
                notificationsAsked = true,
                themeMode = ThemeMode.DARK,
            )
        }
        assertEquals(42L, updated.activeSemesterId)
        assertEquals("KA", updated.selectedStateCode)
        assertEquals(ThemeMode.DARK, updated.themeMode)
        assertEquals(updated, repository.settings.first())
        assertEquals(updated, repository.getSettings())

        val cleared = repository.updateSettings { it.copy(selectedStateCode = null, activeSemesterId = null) }
        assertNull(cleared.selectedStateCode)
        assertNull(cleared.activeSemesterId)
        val reread = repository.settings.first()
        assertNull(reread.selectedStateCode)
        assertNull(reread.activeSemesterId)
        assertTrue(reread.onboardingCompleted)
    }
}
