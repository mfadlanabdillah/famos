package id.famos.app.core.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

enum class NavMotionKind { TAB_SWITCH, DEPTH, INSTANT }

/**
 * The single source of screen-transition style. Tabs are peers (quick fade); anything that goes
 * deeper or comes back slides horizontally with a fade. Back is the mirror of forward.
 */
object NavMotion {
    const val TAB_MS = 150
    const val DEPTH_MS = 300
    const val FADE_THROUGH_MS = 300

    /** Material "emphasized" easing. */
    private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    fun kind(from: String?, to: String?, tabs: Set<String>, animations: Boolean): NavMotionKind = when {
        !animations || from == null -> NavMotionKind.INSTANT
        from in tabs && to in tabs -> NavMotionKind.TAB_SWITCH
        else -> NavMotionKind.DEPTH
    }

    /** Entering screen when moving forward (or [pop] = entering the screen we return to). */
    fun enter(kind: NavMotionKind, pop: Boolean): EnterTransition = when (kind) {
        NavMotionKind.INSTANT -> EnterTransition.None
        NavMotionKind.TAB_SWITCH -> fadeIn(tween(TAB_MS))
        NavMotionKind.DEPTH ->
            slideInHorizontally(tween(DEPTH_MS, easing = Emphasized)) { w -> if (pop) -w / 10 else w / 4 } +
                fadeIn(tween(DEPTH_MS, easing = Emphasized))
    }

    /** Leaving screen when moving forward (or [pop] = the screen being closed). */
    fun exit(kind: NavMotionKind, pop: Boolean): ExitTransition = when (kind) {
        NavMotionKind.INSTANT -> ExitTransition.None
        NavMotionKind.TAB_SWITCH -> fadeOut(tween(TAB_MS))
        NavMotionKind.DEPTH ->
            slideOutHorizontally(tween(DEPTH_MS, easing = Emphasized)) { w -> if (pop) w / 4 else -w / 10 } +
                fadeOut(tween(DEPTH_MS, easing = Emphasized))
    }
}
