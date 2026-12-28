package sy.medpro.watani.ui.drawer

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import sy.medpro.watani.data.SavedMistakeItem
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.goldInk

// Wave 5 cluster 5 batch 5.2: the wrong-answers, favorites and
// notes branch children, split out of AllDrawerScreens.kt (same
// package); verbatim moves; behaviour unchanged.

@Composable
internal fun WrongAnswersAnkiCard(count: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("بطاقات Anki الخاطئة"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = brandInk())
                Text(sy.medpro.watani.data.tr("$count بطاقة بانتظار المراجعة"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Text(sy.medpro.watani.data.tr("راجعها الآن"), color = brandInk(), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

@Composable
internal fun WrongAnswersEmpty(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = goldInk().copy(alpha = 0.18f),
                modifier = Modifier.size(96.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.CheckCircle, contentDescription = null,
                        tint = brandInk(),
                        modifier = Modifier.size(48.dp)
                    )
                }
            }
            Text(sy.medpro.watani.data.tr("لا توجد أخطاء مسجلة حالياً."),
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                textAlign = TextAlign.Center
            )
            Text(sy.medpro.watani.data.tr("أي سؤال تخطئ في حله سيُحفظ هنا تلقائياً للمراجعة بدون إنترنت."),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(sy.medpro.watani.data.tr("عودة"))
            }
        }
    }
}

@Composable
internal fun WrongAnswersList(
    savedMistakes: List<SavedMistakeItem>,
    onRemove: (SavedMistakeItem) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier = modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaroonPrimary)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(sy.medpro.watani.data.tr("إجمالي الأخطاء المحفوظة للمراجعة: ${savedMistakes.size}"),
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
        }
        items(savedMistakes, key = { it.id }) { mistake ->
            WrongAnswerRow(mistake = mistake) { onRemove(mistake) }
        }
    }
}

@Composable
internal fun WrongAnswerRow(mistake: SavedMistakeItem, onRemove: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = brandInk().copy(alpha = 0.1f), shape = MaterialTheme.shapes.extraSmall) {
                    Text(sy.medpro.watani.data.tr(mistake.subjectTitle),
                        color = brandInk(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                TextButton(onClick = onRemove) {
                    Text(sy.medpro.watani.data.tr("حذف"), color = brandInk(), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr(mistake.questionText), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(sy.medpro.watani.data.tr("الجواب الصحيح: ${mistake.correctAnswer}"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = brandInk())
        }
    }
}

@Composable
internal fun FavoritesEmpty(onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = goldInk().copy(alpha = 0.18f),
                modifier = Modifier.size(96.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Favorite, contentDescription = null,
                        tint = brandInk(),
                        modifier = Modifier.size(48.dp)
                    )
                }
            }
            Text(sy.medpro.watani.data.tr("لا توجد عناصر مضافة للمفضلة حالياً."),
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                textAlign = TextAlign.Center
            )
            Text(sy.medpro.watani.data.tr("يمكنك إضافة الأسئلة أو الحالات إلى المفضلة بالضغط على أيقونة القلب في بطاقة السؤال أو شاشة " +
                    "الحالة السريرية."),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(sy.medpro.watani.data.tr("تصفح الأقسام"))
            }
        }
    }
}

@Composable
internal fun FavoriteRow(item: String, onRemove: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(item, fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Delete, contentDescription = sy.medpro.watani.data.tr("حذف"), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

// Reads the notes list from the JSON array the screen persists
// — MyNotesScreen's notesList initialiser, verbatim.
internal fun loadNotesJson(prefs: SharedPreferences): List<String> =
    prefs.getString("notes_json", "[]")?.let { json ->
        try {
            val arr = JSONArray(json)
            buildList { for (i in 0 until arr.length()) add(arr.getString(i)) }
        } catch (_: Exception) { emptyList<String>() }
    } ?: emptyList()

// Persists the notes list as the JSON array the screen reads
// back — the save body shared by MyNotesScreen's add and delete
// paths, verbatim.
internal fun saveNotesJson(prefs: SharedPreferences, notes: List<String>) {
    val arr = JSONArray()
    notes.forEach { arr.put(it) }
    prefs.edit().putString("notes_json", arr.toString()).apply()
}

@Composable
internal fun MyNotesList(notes: List<String>, onDelete: (String) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier) {
        items(notes) { note ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(note, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onDelete(note) }) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
