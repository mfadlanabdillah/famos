package id.famos.app.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NavMotionTest {
    private val tabs = setOf("dashboard", "assets", "bills", "stock", "settings")

    @Test fun tabToTabFades() {
        assertEquals(NavMotionKind.TAB_SWITCH, NavMotion.kind("dashboard", "stock", tabs, animations = true))
        assertEquals(NavMotionKind.TAB_SWITCH, NavMotion.kind("settings", "assets", tabs, animations = true))
    }

    @Test fun anythingInvolvingADeeperScreenSlides() {
        assertEquals(NavMotionKind.DEPTH, NavMotion.kind("dashboard", "asset/{id}", tabs, animations = true))
        assertEquals(NavMotionKind.DEPTH, NavMotion.kind("asset/{id}", "asset-form?id={id}", tabs, animations = true))
        assertEquals(NavMotionKind.DEPTH, NavMotion.kind("record/{type}/{id}", "bills", tabs, animations = true))
        assertEquals(NavMotionKind.DEPTH, NavMotion.kind("ai", "settings", tabs, animations = true))
    }

    @Test fun firstDestinationAndReducedMotionAreInstant() {
        assertEquals(NavMotionKind.INSTANT, NavMotion.kind(null, "dashboard", tabs, animations = true))
        assertEquals(NavMotionKind.INSTANT, NavMotion.kind("dashboard", "asset/{id}", tabs, animations = false))
        assertEquals(NavMotionKind.INSTANT, NavMotion.kind("dashboard", "stock", tabs, animations = false))
    }
}
