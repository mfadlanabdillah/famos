package id.famos.app.core.domain

import java.io.File
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

class ImportAppsTest {
    private val allPackages = ImportApps.all.flatMap { it.packages }

    @Test
    fun packagesAreUnique() {
        assertEquals(allPackages.size, allPackages.toSet().size)
    }

    @Test
    fun everyPackageIsDeclaredInManifestQueries() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val queried = Regex("""<package android:name="([^"]+)"""").findAll(manifest).map { it.groupValues[1] }.toSet()
        assertEquals(allPackages.toSet(), queried)
    }

    @Test
    fun jeniusIsSmbc() {
        assertNotNull(ImportApps.forPackage("com.btpn.dc"))
        assertTrue(ImportApps.forPackage("com.btpn.dc")!!.label.contains("SMBC"))
    }
}
