package id.famos.app.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun themeModeDefaultsToSystemAndPersists() = runTest {
        val store = SettingsStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.root.resolve("s.preferences_pb") })
        assertEquals(ThemeMode.SYSTEM, store.current().themeMode)
        store.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, store.current().themeMode)
    }
}
