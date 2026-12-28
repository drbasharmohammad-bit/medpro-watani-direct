// Design-token literals (paddings, radii, type sizes) are named
// by their use site here, like Color.kt's palette definitions.
@file:Suppress("MagicNumber")

package sy.medpro.watani.ui.crossword

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonContainer
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.SuccessGreen
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk
import sy.medpro.watani.ui.theme.lineColor

/** Maroon header with the gold rule, per the approved mockup. */
@Composable
internal fun CrosswordHeader(
    title: String,
    subtitle: String,
    points: Int?,
    onBack: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(MaroonPrimary)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = sy.medpro.watani.data.tr("رجوع"),
                    tint = Color.White
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = sy.medpro.watani.data.tr(title),
                    fontFamily = ThmanyahFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    color = Color.White
                )
                Text(text = sy.medpro.watani.data.tr(subtitle),
                    fontFamily = ThmanyahFontFamily,
                    fontSize = 14.sp,
                    color = MaroonContainer
                )
            }
            if (points != null) PointsChip(points)
        }
        Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(GoldAccent))
    }
}

@Composable
internal fun PointsChip(points: Int) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, GoldAccent, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = sy.medpro.watani.data.tr("نقاطي $points"),
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = GoldAccent
        )
    }
}

@Composable
internal fun CrosswordLoading(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = brandInk())
            Spacer(modifier = Modifier.height(14.dp))
            Text(text = sy.medpro.watani.data.tr(text),
                fontFamily = ThmanyahFontFamily,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
internal fun CrosswordMessage(title: String, body: String, actionLabel: String, onAction: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = sy.medpro.watani.data.tr(title),
                fontFamily = ThmanyahFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = brandInk(),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = body,
                fontFamily = ThmanyahFontFamily,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            GoldButton(actionLabel, onAction)
        }
    }
}

@Composable
internal fun GoldButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaroonPrimary)
            .clickable(onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 12.dp)
    ) {
        Text(text = sy.medpro.watani.data.tr(label),
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = GoldAccent
        )
    }
}

/** Subject picker: every subject open, with its solved count. */
@Composable
internal fun CrosswordSubjectList(
    completedBySubject: Map<Int, Int>,
    onDaily: () -> Unit,
    onSubject: (CrosswordSubject) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { DailyBoardCard(onDaily) }
        items(CrosswordSubjects.ALL, key = { it.id }) { subject ->
            SubjectRow(subject, completedBySubject[subject.id] ?: 0) { onSubject(subject) }
        }
    }
}

@Composable
private fun DailyBoardCard(onDaily: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaroonPrimary)
            .clickable(onClick = onDaily)
            .padding(18.dp)
    ) {
        Text(text = sy.medpro.watani.data.tr("لوحة اليوم"),
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = GoldAccent
        )
        Text(text = sy.medpro.watani.data.tr("لوحة منوّعة جديدة كل يوم من كل المواد"),
            fontFamily = ThmanyahFontFamily,
            fontSize = 15.sp,
            color = Color.White
        )
    }
}

@Composable
private fun SubjectRow(subject: CrosswordSubject, completed: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, lineColor(), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = sy.medpro.watani.data.tr(subject.name),
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(text = sy.medpro.watani.data.tr("أكملت $completed من ${subject.boardCount}"),
            fontFamily = ThmanyahFontFamily,
            fontSize = 14.sp,
            color = goldInk()
        )
    }
}

/** The 100 boards of a subject — all open, solve in any order. */
@Composable
internal fun CrosswordBoardGrid(
    subject: CrosswordSubject,
    completed: Set<Int>,
    started: Set<Int>,
    onBoard: (Int) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items((0 until subject.boardCount).toList(), key = { it }) { index ->
            BoardTile(index, index in completed, index in started) { onBoard(index) }
        }
    }
}

@Composable
private fun BoardTile(index: Int, isCompleted: Boolean, isStarted: Boolean, onClick: () -> Unit) {
    val background = when {
        isCompleted -> SuccessGreen.copy(alpha = 0.16f)
        isStarted -> MaroonContainer
        else -> MaterialTheme.colorScheme.surface
    }
    Box(
        modifier = Modifier
            .size(62.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .border(1.dp, lineColor(), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isCompleted) {
            Icon(
                Icons.Filled.Check,
                contentDescription = sy.medpro.watani.data.tr("مكتملة"),
                tint = SuccessGreen,
                modifier = Modifier.align(Alignment.TopEnd).size(16.dp).padding(2.dp)
            )
        }
        Text(text = sy.medpro.watani.data.tr("${index + 1}"),
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = if (isCompleted) SuccessGreen else brandInk()
        )
        if (isStarted) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(GoldAccent)
            )
        }
    }
}
