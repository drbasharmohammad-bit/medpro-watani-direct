package sy.medpro.watani.ui.concepts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonPrimary

/** The header row of [ConceptDiffTable] (detekt cure, batch 5.3
 * follow-up), verbatim. */
@Composable
internal fun ConceptDiffTableHeader(columns: List<String>) {
    // Header row.
    Row(modifier = Modifier.background(MaroonPrimary)) {
        columns.forEach { column ->
            Box(
                modifier = Modifier
                    .width(150.dp)
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Text(
                    column,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

/** One body row of [ConceptDiffTable] with its divider, verbatim. */
@Composable
internal fun ConceptDiffTableRow(
    columns: List<String>,
    row: List<String>,
    rowIndex: Int,
    isLast: Boolean
) {
    Row(
        modifier = Modifier.background(
            if (rowIndex % 2 == 0) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            }
        )
    ) {
        columns.indices.forEach { colIndex ->
            Box(
                modifier = Modifier
                    .width(150.dp)
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Text(
                    row.getOrNull(colIndex) ?: "",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (colIndex == 0) FontWeight.Bold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
    if (!isLast) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    }
}
