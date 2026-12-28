package sy.medpro.watani.ui.home

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.DayGoalItem
import sy.medpro.watani.data.DayGoalsMath
import sy.medpro.watani.data.DayGoalsStore
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libAccentText
import sy.medpro.watani.ui.theme.PENDING_ROSE_ALPHA
import sy.medpro.watani.ui.theme.SmallRose
import sy.medpro.watani.ui.theme.brandInk

@Composable
internal fun GoalItemsSection(
    data: GoalItemsData,
    context: Context,
    onTextChange: (String) -> Unit,
    onAfterChange: () -> Unit
) {
    val items = data.items
    val girl = data.girl
    GoalItemsHeader(items = items, girl = girl)
    if (items.isEmpty()) {
        Text(sy.medpro.watani.data.tr(if (girl) {
                "لا أهداف مكتوبة لليوم — اكتبي مادة تدرسينها اليوم أو أي هدف تريدين إنجازه."
            } else {
                "لا أهداف مكتوبة لليوم — اكتب مادة تدرسها اليوم أو أي هدف تريد إنجازه."
            }),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.padding(top = 6.dp)
        )
    }
    items.forEach { item ->
        GoalItemRow(
            item = item,
            items = items,
            girl = girl,
            context = context,
            onAfterChange = onAfterChange
        )
    }
    if (items.size < DayGoalsMath.MAX_ITEMS) {
        GoalAddRow(
            text = data.newGoalText,
            onTextChange = onTextChange,
            onAdd = {
                val updated = DayGoalsMath.addItem(items, data.newGoalText, DayGoalsStore.nextId(context))
                if (updated.size > items.size) {
                    DayGoalsStore.saveItems(context, updated)
                    onTextChange("")
                    onAfterChange()
                }
            }
        )
    } else {
        GoalMaxReachedNote()
    }
}

@Composable
internal fun GoalItemsHeader(items: List<DayGoalItem>, girl: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(sy.medpro.watani.data.tr("أهداف اليوم المكتوبة"),
            fontWeight = FontWeight.Bold, fontSize = 13.sp, color = brandInk(),
            modifier = Modifier.weight(1f)
        )
        if (items.isNotEmpty()) {
            Text(sy.medpro.watani.data.tr(if (girl) {
                    "أنجزتِ ${DayGoalsMath.doneCount(items)} من ${items.size}"
                } else {
                    "أنجزت ${DayGoalsMath.doneCount(items)} من ${items.size}"
                }),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
internal fun GoalToggleBox(
    item: DayGoalItem,
    items: List<DayGoalItem>,
    girl: Boolean,
    context: Context,
    onAfterChange: () -> Unit
) {
    if (girl) {
        // Girl (doctor's scope): progress is
        // marked with roses instead of checkboxes
        // — a full rose for a done goal, a faint
        // rose for a pending one. Same toggle,
        // appearance only.
        Box(
            modifier = Modifier
                .size(40.dp)
                .clickable {
                    DayGoalsStore.saveItems(context, DayGoalsMath.toggleItem(items, item.id))
                    onAfterChange()
                },
            contentAlignment = Alignment.Center
        ) {
            SmallRose(
                modifier = Modifier.size(24.dp)
                    .alpha(if (item.done) 1f else PENDING_ROSE_ALPHA)
            )
        }
    } else {
        Checkbox(
            checked = item.done,
            onCheckedChange = {
                DayGoalsStore.saveItems(context, DayGoalsMath.toggleItem(items, item.id))
                onAfterChange()
            }
        )
    }
}

@Composable
internal fun GoalItemRow(
    item: DayGoalItem,
    items: List<DayGoalItem>,
    girl: Boolean,
    context: Context,
    onAfterChange: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        GoalToggleBox(
            item = item,
            items = items,
            girl = girl,
            context = context,
            onAfterChange = onAfterChange
        )
        Text(sy.medpro.watani.data.tr(item.text),
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
            textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (item.done) 0.55f else 0.9f)
        )
        IconButton(onClick = {
            DayGoalsStore.saveItems(context, DayGoalsMath.removeItem(items, item.id))
            onAfterChange()
        }) {
            Icon(Icons.Default.Delete, contentDescription = sy.medpro.watani.data.tr("حذف الهدف"), tint = libAccentText())
        }
    }
}

@Composable
internal fun GoalAddRow(text: String, onTextChange: (String) -> Unit, onAdd: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { onTextChange(it.take(GOAL_TEXT_MAX_CHARS)) },
            label = { Text(sy.medpro.watani.data.tr("هدف جديد — مادة أو مهمة اليوم")) },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = onAdd,
            colors = ButtonDefaults.buttonColors(containerColor = LibColors.Maroon),
            shape = MaterialTheme.shapes.medium
        ) {
            Text(sy.medpro.watani.data.tr("إضافة"), fontSize = 13.sp)
        }
    }
}

@Composable
internal fun GoalMaxReachedNote() {
    Text(sy.medpro.watani.data.tr("وصلت للحد الأقصى لأهداف اليوم (${DayGoalsMath.MAX_ITEMS})."),
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
internal fun GoalFocusRow(minutesToday: Int, sessionsToday: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.Timer, contentDescription = null,
            tint = libAccentText(), modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(sy.medpro.watani.data.tr("تركيز اليوم: $minutesToday دقيقة · $sessionsToday جلسة"),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
    }
}

/** The written-goals facts [GoalItemsSection] renders from. */
internal class GoalItemsData(
    val items: List<DayGoalItem>,
    val girl: Boolean,
    val newGoalText: String
)
