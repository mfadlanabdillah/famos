package id.famos.app.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import id.famos.app.core.ui.theme.Spacing

private fun List<MdSpan>.annotated(): AnnotatedString = buildAnnotatedString {
    forEach { span ->
        if (span.bold) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(span.text) } else append(span.text)
    }
}

/** Renders the small markdown subset produced by the AI (see [parseMarkdown]). */
@Composable
fun Markdown(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    val blocks = remember(text) { parseMarkdown(text) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> Text(
                    block.spans.annotated(),
                    style = if (block.level <= 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                    color = color,
                    modifier = Modifier.padding(top = Spacing.s),
                )
                is MdBlock.Paragraph -> Text(block.spans.annotated(), style = MaterialTheme.typography.bodyMedium, color = color)
                is MdBlock.Table -> Column(Modifier.padding(vertical = Spacing.xs)) {
                    block.rows.forEachIndexed { index, row ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            row.forEach { cell ->
                                Text(
                                    cell.annotated(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (index == 0) FontWeight.Bold else null,
                                    color = color,
                                    modifier = Modifier.weight(1f).padding(end = Spacing.xs),
                                )
                            }
                        }
                        if (index == 0) HorizontalDivider(color = color.copy(alpha = 0.2f))
                    }
                }
                is MdBlock.Bullet -> Row {
                    Text(block.marker, style = MaterialTheme.typography.bodyMedium, color = color, modifier = Modifier.width(22.dp))
                    Text(block.spans.annotated(), style = MaterialTheme.typography.bodyMedium, color = color)
                }
            }
        }
    }
}
