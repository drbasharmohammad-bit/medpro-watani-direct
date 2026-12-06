package sy.medpro.watani.ui.osce

// OSCE runner expanded layout, split out of OsceRunnerParts.kt
// (1.2.75): the two-pane branch lives here so the parts file
// stays under detekt's TooManyFunctions cap. Same package,
// same behaviour - only the file changed.

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The expanded two-pane run: instructions + submit on the
 * left, checklist on the right. */
@Composable
internal fun ColumnScope.OsceRunnerExpanded(runner: OsceRunnerState) {
    Row(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OsceRunnerInstructions(runner.station)
            OsceSubmitButton(onSubmit = { runner.submitted = true })
        }
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 28.dp)
        ) {
            osceChecklistItems(
                checklist = runner.checklist,
                checkedItems = runner.checkedItems,
                onToggle = { idx -> runner.toggle(idx) }
            )
        }
    }
}
