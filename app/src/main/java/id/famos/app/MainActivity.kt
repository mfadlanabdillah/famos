package id.famos.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import id.famos.app.core.domain.RefType
import id.famos.app.core.settings.ThemeMode
import id.famos.app.core.ui.theme.FamosTheme
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import id.famos.app.core.ui.NavMotion
import id.famos.app.core.ui.rememberAnimationsEnabled
import id.famos.app.feature.onboarding.OnboardingScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var deepLink by mutableStateOf<DeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) deepLink = intent.toDeepLink()
        val container = famosContainer
        setContent {
            val settings by container.settings.settings.collectAsState(initial = null)
            FamosTheme(settings?.themeMode ?: ThemeMode.SYSTEM) {
                val scope = rememberCoroutineScope()
                val s = settings ?: return@FamosTheme
                Crossfade(
                    targetState = s.onboardingDone,
                    animationSpec = tween(if (rememberAnimationsEnabled()) NavMotion.FADE_THROUGH_MS else 0),
                    label = "onboarding",
                ) { done ->
                    if (!done) {
                        OnboardingScreen(onDone = {
                            scope.launch {
                                container.settings.setOnboardingDone()
                                container.alarmScheduler.scheduleNext()
                            }
                        })
                    } else {
                        FamosNav(deepLink, onDeepLinkHandled = { deepLink = null })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.toDeepLink()?.let { deepLink = it }
    }

    private fun Intent.toDeepLink(): DeepLink? {
        if (getStringExtra(EXTRA_OPEN) == OPEN_BUDGET) return DeepLink(null, null, budget = true)
        if (getStringExtra(EXTRA_OPEN) == OPEN_REPORT) return getStringExtra(EXTRA_MONTH)?.let { DeepLink(null, null, reportMonth = it) }
        val type = getStringExtra(EXTRA_REF_TYPE)?.let { runCatching { RefType.valueOf(it) }.getOrNull() } ?: return null
        val id = getStringExtra(EXTRA_REF_ID) ?: return null
        return DeepLink(type, id)
    }

    companion object {
        const val EXTRA_REF_TYPE = "ref_type"
        const val EXTRA_REF_ID = "ref_id"
        const val EXTRA_OPEN = "open"
        const val OPEN_BUDGET = "budget"
        const val OPEN_REPORT = "report"
        const val EXTRA_MONTH = "month"
    }
}
