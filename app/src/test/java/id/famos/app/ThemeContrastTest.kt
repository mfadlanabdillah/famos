package id.famos.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import id.famos.app.core.ui.theme.DarkFamosColors
import id.famos.app.core.ui.theme.FamosColors
import id.famos.app.core.ui.theme.LightFamosColors
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG contrast of the design-system pairs: 4.5:1 for text, 3:1 for large text and icons. */
class ThemeContrastTest {
    private fun ratio(a: Color, b: Color): Double {
        val l1 = a.luminance().toDouble()
        val l2 = b.luminance().toDouble()
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun check(name: String, fg: Color, bg: Color, min: Double, failures: MutableList<String>) {
        val r = ratio(fg, bg)
        if (r < min) failures += "$name %.2f < $min".format(r)
    }

    private fun failures(c: FamosColors, mode: String): List<String> {
        val f = mutableListOf<String>()
        check("$mode onPrimary/primary", c.onPrimary, c.primary, 4.5, f)
        check("$mode onSecondary/secondary", c.onSecondary, c.secondary, 4.5, f)
        check("$mode onAccent/accent", c.onAccent, c.accent, 4.5, f)
        check("$mode stamp/paper", c.stamp, c.paper, 4.5, f)
        check("$mode folder/paper", c.folder, c.paper, 3.0, f)
        check("$mode document/paper", c.document, c.paper, 3.0, f)
        check("$mode onSurface/surface", c.onSurface, c.surface, 4.5, f)
        check("$mode onSurface/background", c.onSurface, c.background, 4.5, f)
        check("$mode onSurfaceVariant/surface", c.onSurfaceVariant, c.surface, 4.5, f)
        check("$mode onSurfaceVariant/background", c.onSurfaceVariant, c.background, 4.5, f)
        check("$mode primary/surface", c.primary, c.surface, 3.0, f)
        check("$mode primary/background", c.primary, c.background, 3.0, f)
        check("$mode secondary/surface", c.secondary, c.surface, 3.0, f)
        check("$mode statusOverdue/surface", c.statusOverdue, c.surface, 3.0, f)
        check("$mode statusOk/surface", c.statusOk, c.surface, 3.0, f)
        listOf("bill" to c.bill, "stock" to c.stock, "service" to c.service).forEach { (n, cat) ->
            check("$mode $n onContainer/container", cat.onContainer, cat.container, 4.5, f)
        }
        return f
    }

    @Test fun lightPairsAreReadable() {
        val f = failures(LightFamosColors, "light")
        assertTrue(f.joinToString(), f.isEmpty())
    }

    @Test fun darkPairsAreReadable() {
        val f = failures(DarkFamosColors, "dark")
        assertTrue(f.joinToString(), f.isEmpty())
    }
}
