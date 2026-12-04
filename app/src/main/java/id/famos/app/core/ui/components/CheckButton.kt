package id.famos.app.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.famos.app.core.ui.rememberAnimationsEnabled
import id.famos.app.core.ui.theme.FamosTheme
import id.famos.app.core.ui.theme.Radius
import kotlinx.coroutines.delay

/**
 * Square ✓ action for list rows. On tap it fills with the folder green and a confirm haptic, then
 * calls [onClick] after a short delay so the feedback is visible. [label] is the accessibility description.
 */
@Composable
fun CheckButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = FamosTheme.colors
    val haptics = LocalHapticFeedback.current
    val animate = rememberAnimationsEnabled()
    var done by remember { mutableStateOf(false) }
    val fill by animateColorAsState(if (done) colors.statusOk else Color.Transparent, tween(if (animate) 200 else 0), label = "check-fill")
    val tint by animateColorAsState(if (done) colors.onPrimary else colors.folder, tween(if (animate) 200 else 0), label = "check-tint")
    LaunchedEffect(done) {
        if (done) {
            if (animate) delay(250)
            onClick()
            done = false
        }
    }
    Box(
        modifier
            .size(48.dp)
            .clip(RoundedCornerShape(Radius.s))
            .background(fill)
            .border(1.5.dp, if (done) colors.statusOk else colors.outline, RoundedCornerShape(Radius.s))
            .clickable {
                if (!done) {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    done = true
                }
            }
            .semantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Default.Check, contentDescription = null, tint = tint) }
}
