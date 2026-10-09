package id.famos.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTextInput
import id.famos.app.core.ui.AmountField
import id.famos.app.core.ui.formatSigned
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AmountFieldTest {
    @get:Rule val rule = createComposeRule()

    @Test fun caretStaysAtEndWhileSeparatorsAreInserted() {
        var value by mutableStateOf("")
        rule.setContent { AmountField(value, { value = it }, "Saldo awal (Rp)") }
        val field = rule.onNode(hasSetTextAction())
        "1234567".forEach { digit ->
            field.performTextInput(digit.toString())
            rule.waitForIdle()
            val text = value
            val caret = field.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
            assertEquals("caret after typing up to '$text'", text.length, caret.start)
            assertEquals(text.length, caret.end)
        }
        assertEquals("1.234.567", value)
    }

    @Test fun signedFormat() {
        assertEquals("+Rp4.955.000", formatSigned(4_955_000))
        assertEquals("−Rp300.000", formatSigned(-300_000))
        assertEquals("Rp0", formatSigned(0))
    }
}
