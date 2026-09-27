package id.famos.app.core.ui

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** False when the user turned animations off (animator duration scale 0). */
@Composable
fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}

/** Animates from 0 to [target] once (instant when animations are off). */
@Composable
fun rememberCountUp(target: Long): Long {
    val animate = rememberAnimationsEnabled()
    val value = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (animate) 0f else target.toFloat()) }
    androidx.compose.runtime.LaunchedEffect(target) {
        value.animateTo(target.toFloat(), androidx.compose.animation.core.tween(if (animate) 700 else 0))
    }
    return value.value.toLong()
}
