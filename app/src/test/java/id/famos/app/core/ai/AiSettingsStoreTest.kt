package id.famos.app.core.ai

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AiSettingsStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun defaultsAndUpdates() = runTest {
        val store = AiSettingsStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.root.resolve("ai.preferences_pb") })
        assertEquals(AiConfig("https://ai.sumopod.com/v1", "glm-5.3-flash", false), store.current())
        store.setBaseUrl("https://example.com/v1/")
        store.setModel(" gpt-5-mini ")
        store.setConsent(true)
        assertEquals(AiConfig("https://example.com/v1", "gpt-5-mini", true), store.current())
        assertTrue(runCatching { store.setBaseUrl("http://insecure.test") }.isFailure)
    }
}
