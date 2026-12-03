package sy.medpro.watani.ui.explanation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor

/**
 * One shared explanation section shown after a question is answered.
 * Renders only what the layer actually provides - never an empty card, never a
 * placeholder, never fake content. When there is no explanation it renders nothing.
 *
 * Order (all RTL Arabic):
 *   - Medium-confidence badge when confidence == "medium" ("ثقة متوسطة").
 *   - Long summary block.
 *   - Why the correct answer is correct.
 *   - Why each wrong option is wrong - one entry per option letter present in the
 *     data (any count, any letters, not hardcoded to 4), ordered by optionLetterRank.
 *   - Sources list - shown as given, never invented.
 *   - Flags, when the layer provides them.
 */
/**
 * «إظهار الشرح» gate (doctor's order, build 1.2.3): the layer explanation
 * is long, so it must NOT appear automatically when the student answers.
 * A question WITH an explanation shows only the «إظهار الشرح» button; on
 * tap, the full [ExplanationSection] renders inline in the caller's
 * natural scroll column — no text clipping, no fixed/capped height, no
 * nested scroll. A question WITHOUT an explanation renders nothing (no
 * button). The shown state is keyed on the content itself, so moving to
 * another question resets the gate to the button.
 */
@Composable
fun GatedExplanationSection(content: ExplanationContent?, modifier: Modifier = Modifier) {
    if (content == null || !content.hasAnyText) return
    var shown by remember(content) { mutableStateOf(false) }
    if (!shown) {
        OutlinedButton(
            onClick = { shown = true },
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, brandInk()),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = brandInk())
        ) {
            Text(
                text = "إظهار الشرح",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    } else {
        ExplanationSection(content = content, modifier = modifier)
    }
}

@Composable
fun ExplanationSection(content: ExplanationContent?, modifier: Modifier = Modifier) {
    if (content == null || !content.hasAnyText) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .border(BorderStroke(1.dp, lineColor()), RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) {
        // Medium-confidence badge - visible, never silent.
        if (content.isMediumConfidence) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = brandInk(), modifier = Modifier.size(16.dp))
                Text(
                    text = "ثقة متوسطة",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = brandInk()
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Long summary block.
        val summary = content.summary
        if (!summary.isNullOrBlank()) {
            Text(
                text = summary,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Why the correct answer is correct.
        val whyCorrect = content.whyCorrect
        if (!whyCorrect.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "لماذا الإجابة الصحيحة صحيحة:",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = whyCorrect,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Why each wrong option is wrong - the letters and their texts come entirely
        // from the layer data (any count, any letters).
        if (content.whyWrong.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "لماذا الخيارات الأخرى غير صحيحة:",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                content.whyWrong.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${pair.first}.",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = brandInk()
                        )
                        Text(
                            text = pair.second,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Sources list, shown exactly as given.
        if (content.sources.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "المصادر:",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = brandInk()
            )
            Spacer(modifier = Modifier.height(4.dp))
            content.sources.forEach { source ->
                Text(
                    text = source,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                )
            }
        }

        // Flags, when the layer provides them.
        if (content.flags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = content.flags.joinToString(separator = "  •  "),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = goldInk()
            )
        }
    }
}
