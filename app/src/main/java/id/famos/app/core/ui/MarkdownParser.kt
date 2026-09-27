package id.famos.app.core.ui

data class MdSpan(val text: String, val bold: Boolean)

sealed interface MdBlock {
    data class Heading(val level: Int, val spans: List<MdSpan>) : MdBlock
    data class Paragraph(val spans: List<MdSpan>) : MdBlock
    data class Bullet(val marker: String, val spans: List<MdSpan>) : MdBlock

    /** First row is the header. Each cell is a list of spans. */
    data class Table(val rows: List<List<List<MdSpan>>>) : MdBlock
}

private val HEADING = Regex("^(#{1,3})\\s+(.*)$")
private val UNORDERED = Regex("^[-*]\\s+(.*)$")
private val ORDERED = Regex("^(\\d+)[.)]\\s+(.*)$")
private val TABLE_SEPARATOR = Regex("^\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?$")

/** Minimal markdown for AI answers: headings, bold, bullet/numbered lists, simple tables, paragraphs. */
fun parseMarkdown(text: String): List<MdBlock> {
    val blocks = mutableListOf<MdBlock>()
    val paragraph = mutableListOf<String>()
    val table = mutableListOf<List<List<MdSpan>>>()
    fun flushTable() {
        if (table.isNotEmpty()) {
            blocks += MdBlock.Table(table.toList())
            table.clear()
        }
    }
    fun flush() {
        flushTable()
        if (paragraph.isNotEmpty()) {
            blocks += MdBlock.Paragraph(parseInline(paragraph.joinToString(" ")))
            paragraph.clear()
        }
    }
    for (raw in text.lines()) {
        val line = raw.trim()
        if (line.startsWith("|")) {
            if (paragraph.isNotEmpty()) { blocks += MdBlock.Paragraph(parseInline(paragraph.joinToString(" "))); paragraph.clear() }
            if (!TABLE_SEPARATOR.matches(line)) {
                table += line.trim('|').split("|").map { parseInline(it.trim()) }
            }
            continue
        }
        flushTable()
        when {
            line.isEmpty() -> flush()
            HEADING.matches(line) -> {
                flush()
                val m = HEADING.find(line)!!
                blocks += MdBlock.Heading(m.groupValues[1].length, parseInline(m.groupValues[2].trim('#', ' ')))
            }
            UNORDERED.matches(line) -> {
                flush()
                blocks += MdBlock.Bullet("•", parseInline(UNORDERED.find(line)!!.groupValues[1]))
            }
            ORDERED.matches(line) -> {
                flush()
                val m = ORDERED.find(line)!!
                blocks += MdBlock.Bullet("${m.groupValues[1]}.", parseInline(m.groupValues[2]))
            }
            else -> paragraph += line
        }
    }
    flush()
    return blocks
}

private fun parseInline(text: String): List<MdSpan> {
    val spans = mutableListOf<MdSpan>()
    var i = 0
    val plain = StringBuilder()
    while (i < text.length) {
        if (text.startsWith("**", i)) {
            val end = text.indexOf("**", i + 2)
            if (end > i + 2) {
                if (plain.isNotEmpty()) { spans += MdSpan(plain.toString(), false); plain.clear() }
                spans += MdSpan(text.substring(i + 2, end), true)
                i = end + 2
                continue
            }
        }
        plain.append(text[i])
        i++
    }
    if (plain.isNotEmpty()) spans += MdSpan(plain.toString(), false)
    return spans
}
