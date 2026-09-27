package id.famos.app.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownParserTest {
    @Test fun blocks() {
        val md = """
            ## Ringkasan
            Total **Rp1.200.000** bulan ini.

            - Listrik naik
            * Gas **boros**
            1. Bayar IPL
        """.trimIndent()
        val blocks = parseMarkdown(md)
        assertEquals(
            listOf(
                MdBlock.Heading(2, listOf(MdSpan("Ringkasan", false))),
                MdBlock.Paragraph(listOf(MdSpan("Total ", false), MdSpan("Rp1.200.000", true), MdSpan(" bulan ini.", false))),
                MdBlock.Bullet("•", listOf(MdSpan("Listrik naik", false))),
                MdBlock.Bullet("•", listOf(MdSpan("Gas ", false), MdSpan("boros", true))),
                MdBlock.Bullet("1.", listOf(MdSpan("Bayar IPL", false))),
            ),
            blocks,
        )
    }

    @Test fun unclosedBoldIsLiteral() {
        assertEquals(listOf(MdBlock.Paragraph(listOf(MdSpan("a **b", false)))), parseMarkdown("a **b"))
    }

    @Test fun multilineParagraphJoins() {
        assertEquals(listOf(MdBlock.Paragraph(listOf(MdSpan("baris satu baris dua", false)))), parseMarkdown("baris satu\nbaris dua"))
    }
}
