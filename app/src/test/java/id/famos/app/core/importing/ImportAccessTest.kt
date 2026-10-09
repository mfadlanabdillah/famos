package id.famos.app.core.importing

import android.content.Context
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ImportAccessTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun install(pkg: String) {
        shadowOf(context.packageManager).installPackage(PackageInfo().apply { packageName = pkg })
    }

    @Test fun listsOnlyInstalledKnownApps() {
        install("id.co.bri.brimo")
        install("ovo.id")
        install("com.unrelated.app")
        val apps = ImportAccess.installedApps(context.packageManager)
        assertEquals(listOf("id.co.bri.brimo", "ovo.id"), apps.map { it.packageName })
        assertEquals(listOf("BRImo", "OVO"), apps.map { it.app.label })
    }

    @Test fun noKnownAppInstalledGivesEmptyList() {
        assertTrue(ImportAccess.installedApps(context.packageManager).isEmpty())
    }

    @Test fun permissionIsNotGrantedByDefault() {
        assertEquals(false, ImportAccess.isGranted(context))
    }
}
