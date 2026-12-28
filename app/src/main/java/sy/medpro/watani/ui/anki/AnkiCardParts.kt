@file:Suppress("MaxLineLength") // نصوص عربية طويلة

package sy.medpro.watani.ui.anki

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.successInk

@Composable
internal fun ColumnScope.AnkiAllMasteredBox(onBack: () -> Unit) {
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(Icons.Default.Style, contentDescription = null, tint = brandInk(), modifier = Modifier.size(64.dp))
            Text(sy.medpro.watani.data.tr("لقد أتقنت جميع البطاقات المتاحة."),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = brandInk(),
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                modifier = Modifier.heightIn(min = 50.dp),
                shape = MaterialTheme.shapes.medium) {
                Text(sy.medpro.watani.data.tr("رجوع"))
            }
        }
    }
}

@Composable
internal fun ColumnScope.AnkiNothingDueBox(onBackToPicker: () -> Unit) {
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(Icons.Default.Style, contentDescription = null, tint = brandInk(), modifier = Modifier.size(64.dp))
            Text(sy.medpro.watani.data.tr("لا توجد بطاقات مستحقة الآن في هذا النطاق."),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = brandInk(),
                textAlign = TextAlign.Center
            )
            Text(sy.medpro.watani.data.tr("البطاقات التي راجعتها ستعود إليك في مواعيدها المجدولة حسب تقييمك لها."), fontSize = 14.sp, textAlign = TextAlign.Center)
            Button(
                onClick = onBackToPicker,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                modifier = Modifier.heightIn(min = 50.dp),
                shape = MaterialTheme.shapes.medium) {
                Text(sy.medpro.watani.data.tr("اختيار مادة أخرى"))
            }
        }
    }
}

@Composable
internal fun ColumnScope.AnkiFinishedBox(session: AnkiSessionState) {
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(Icons.Default.Style, contentDescription = null, tint = brandInk(), modifier = Modifier.size(64.dp))
            Text(sy.medpro.watani.data.tr("أتممت مراجعة جميع البطاقات بنجاح!"),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = brandInk(),
                textAlign = TextAlign.Center
            )
            Text(sy.medpro.watani.data.tr("راجعت في هذه الجلسة: ${session.reviewedThisSession}"), fontSize = 15.sp)
            Text(sy.medpro.watani.data.tr("أتقنتها في هذه الجلسة: ${session.newlyMasteredThisSession}"), fontSize = 15.sp, color = successInk())
            Text(sy.medpro.watani.data.tr("بطاقات متبقية في القائمة: ${(session.queue.size - session.currentIndex).coerceAtLeast(0)}"), fontSize = 15.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { session.rebuildSession() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    shape = MaterialTheme.shapes.medium) {
                    Text(sy.medpro.watani.data.tr("إعادة الجلسة"))
                }
                Button(
                    onClick = { session.backToPicker() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    shape = MaterialTheme.shapes.medium) {
                    Text(sy.medpro.watani.data.tr("اختيار مادة أخرى"), color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.AnkiCardArea(session: AnkiSessionState, card: AnkiCard) {
    LinearProgressIndicator(
        progress = { if (session.queue.isEmpty()) 0f else (session.currentIndex.toFloat() / session.queue.size.toFloat()).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(6.dp),
        color = brandInk(),
        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
    )
    Text(text = sy.medpro.watani.data.tr("${card.subject} — ${card.topic}"),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        textAlign = TextAlign.Center
    )
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 16.dp).clickable { session.showAnswer = !session.showAnswer }
    ) {
        AnkiCardFace(session = session, card = card)
    }
}

@Composable
internal fun AnkiCardFace(session: AnkiSessionState, card: AnkiCard) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp)
            .verticalScroll(androidx.compose.foundation.rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = sy.medpro.watani.data.tr(if (!session.showAnswer) "السؤال (انقر لعرض الإجابة):" else "الإجابة النموذجية:"),
            fontWeight = FontWeight.Bold,
            color = brandInk(),
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(16.dp))
        FlashcardFaceText(
            text = if (!session.showAnswer) card.front else card.back
        )
        AnimatedVisibility(visible = session.showAnswer) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                card.src?.let { src ->
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(sy.medpro.watani.data.tr("المصدر: $src"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
internal fun AnkiGradeArea(session: AnkiSessionState, card: AnkiCard) {
    val context = androidx.compose.ui.platform.LocalContext.current
    if (session.showAnswer) {
        FsrsGradeButtons(
            intervals = AnkiGrade.values().associateWith { g ->
                formatFsrsInterval(
                    FsrsStore.previewIntervalDays(context, card.id.toString(), g)
                )
            },
            onGrade = { session.gradeCurrent(card, it) }
        )
    } else {
        Button(
            onClick = { session.showAnswer = true },
            colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            shape = MaterialTheme.shapes.medium) {
            Text(sy.medpro.watani.data.tr("إظهار الإجابة"), fontSize = 16.sp)
        }
    }
}
