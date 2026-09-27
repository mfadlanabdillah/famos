package id.famos.app.core.photo

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhotoStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val store = PhotoStore(ApplicationProvider.getApplicationContext())

    @Test fun rejectsOverFiveMegabytes() = runTest {
        val big = tmp.newFile("big.jpg").apply { writeBytes(ByteArray((PhotoStore.MAX_BYTES + 1).toInt())) }
        val result = store.import(Uri.fromFile(big))
        assertTrue(result.isFailure)
        assertEquals("Foto maksimal 5 MB", result.exceptionOrNull()!!.message)
        assertTrue(store.dir.listFiles().orEmpty().isEmpty())
    }

    @Test fun storesSmallPhoto() = runTest {
        val small = tmp.newFile("small.jpg").apply { writeBytes(ByteArray(1024) { it.toByte() }) }
        val path = store.import(Uri.fromFile(small)).getOrThrow()
        assertTrue(path.startsWith("photos/"))
        assertTrue(store.file(path).exists())
        store.delete(path)
        assertTrue(!store.file(path).exists())
    }
}
