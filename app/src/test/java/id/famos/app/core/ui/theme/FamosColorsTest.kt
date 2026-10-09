package id.famos.app.core.ui.theme

import androidx.compose.ui.graphics.Color
import id.famos.app.core.domain.RefType
import id.famos.app.core.domain.UsageLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FamosColorsTest {
    @Test fun categoryPerRefType() {
        assertEquals(Color(0xFFE5594F), LightFamosColors.category(RefType.BILL).fg)
        assertEquals(Color(0xFFF2B705), LightFamosColors.category(RefType.STOCK).fg)
        assertEquals(Color(0xFF1FA2E0), LightFamosColors.category(RefType.ASSET).fg)
        assertEquals(Color(0xFFFFD24D), DarkFamosColors.category(RefType.STOCK).fg)
    }

    @Test fun usageLevelColors() {
        assertEquals(LightFamosColors.statusOk, LightFamosColors.usage(UsageLevel.OK))
        assertEquals(LightFamosColors.statusToday, LightFamosColors.usage(UsageLevel.LOW))
        assertEquals(LightFamosColors.statusOverdue, LightFamosColors.usage(UsageLevel.EMPTY))
    }

    @Test fun darkDiffersFromLight() {
        assertNotEquals(LightFamosColors.background, DarkFamosColors.background)
    }
}
