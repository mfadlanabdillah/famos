package id.famos.app.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ImportSettingsStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun storeIn(scope: kotlinx.coroutines.CoroutineScope) =
        ImportSettingsStore(PreferenceDataStoreFactory.create(scope = scope) { tmp.root.resolve("i.preferences_pb") })

    @Test fun startsEmpty() = runTest {
        val store = storeIn(backgroundScope)
        assertTrue(store.current().isEmpty())
        assertTrue(store.enabledPackages().isEmpty())
    }

    @Test fun setAndReadBack() = runTest {
        val store = storeIn(backgroundScope)
        store.set("id.dana", true, "wallet-dana")
        store.set("ovo.id", false, null)
        assertEquals(ImportAppSetting(true, "wallet-dana"), store.current().getValue("id.dana"))
        assertEquals(ImportAppSetting(false, null), store.current().getValue("ovo.id"))
        assertEquals(setOf("id.dana"), store.enabledPackages())
    }

    @Test fun disablingKeepsTheWalletMapping() = runTest {
        val store = storeIn(backgroundScope)
        store.set("id.dana", true, "wallet-dana")
        store.set("id.dana", false, "wallet-dana")
        assertEquals(ImportAppSetting(false, "wallet-dana"), store.current().getValue("id.dana"))
        assertTrue(store.enabledPackages().isEmpty())
    }
}
