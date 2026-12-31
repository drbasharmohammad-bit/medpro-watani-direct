package sy.medpro.watani.ui.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.ImportantPacks
import sy.medpro.watani.data.ParallelQuestionDto
import sy.medpro.watani.data.importantSubjects
import sy.medpro.watani.data.importantTopicsFor
import sy.medpro.watani.ui.SlimBarTitle
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.library.LibCard
import sy.medpro.watani.ui.library.LibColors
import sy.medpro.watani.ui.library.libGoldTint
import sy.medpro.watani.ui.library.libHeading
import sy.medpro.watani.ui.library.libMuted
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.screenBackdrop

/**
 * «أسئلة هامة جداً من دمشق» (1.2.104) — the national section's
 * entry card and its subject list, in the exact visual language
 * of the «دورة كاملة» entry beside it (white LibCard, ivory icon
 * tile, gold underline) and of the subject topic rows. Tapping a
 * subject expands its topics inline; a topic (or the whole
 * subject) opens the ordinary quiz screen.
 */

@Composable
fun DamascusImportantEntryCard(onClick: () -> Unit) {
    LibCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(libGoldTint()),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = null,
                    tint = LibColors.Maroon,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(sy.medpro.watani.data.tr("أسئلة هامة جداً من دمشق"),
                    fontFamily = NotoKufiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = libHeading()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(sy.medpro.watani.data.tr("أهم أسئلة دمشق مرتبة حسب المادة والموضوع — الأقرب لأسئلة الوطني أولاً"),
                    fontSize = 13.sp,
                    color = libMuted()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(LibColors.Gold)
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = LibColors.Chevron,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DamascusImportantScreen(
    onSubjectTopicClick: (String, String?) -> Unit,
    onBack: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var questions by androidx.compose.runtime.remember {
        mutableStateOf<List<ParallelQuestionDto>?>(null)
    }
    var expandedSubject by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        questions = withContext(Dispatchers.IO) { ImportantPacks.damascus(context) }
    }
    // 1.2.115: الرجوع والمادة موسّعة يطويها أولاً خطوة
    // واحدة، ثم يخرج لقسم الوطني — واجهة ونظاماً.
    val stepBack: () -> Unit = {
        if (expandedSubject != null) expandedSubject = null else onBack()
    }
    androidx.activity.compose.BackHandler(enabled = expandedSubject != null) {
        expandedSubject = null
    }
    Scaffold(
        topBar = {
            SlimSubBar(onBack = stepBack, containerColor = MaterialTheme.colorScheme.primary) {
                SlimBarTitle("أسئلة هامة جداً من دمشق")
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(screenBackdrop())
                .padding(16.dp)
        ) {
            DamascusImportantContent(
                questions = questions,
                expandedSubject = expandedSubject,
                onExpandSubject = { expandedSubject = it },
                onSubjectTopicClick = onSubjectTopicClick
            )
        }
    }
}

@Composable
private fun DamascusImportantContent(
    questions: List<ParallelQuestionDto>?,
    expandedSubject: String?,
    onExpandSubject: (String?) -> Unit,
    onSubjectTopicClick: (String, String?) -> Unit
) {
    if (questions == null) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(12.dp))
            Text(sy.medpro.watani.data.tr("جارٍ تحميل الأسئلة…"), fontWeight = FontWeight.Bold)
        }
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(sy.medpro.watani.data.tr("اختر المادة ثم الموضوع للبدء بالأسئلة:"),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        items(importantSubjects(questions), key = { it.first }) { (subject, count) ->
            DamascusSubjectRows(
                subject = subject,
                count = count,
                topics = if (expandedSubject == subject) {
                    importantTopicsFor(questions, subject)
                } else {
                    emptyList()
                },
                onSubjectClick = {
                    onExpandSubject(if (expandedSubject == subject) null else subject)
                },
                onTopicClick = { topic -> onSubjectTopicClick(subject, topic) }
            )
        }
    }
}

/** One subject card plus, when expanded, its topic rows and the
 * whole-subject row — the topic row shape of the subject screen. */
@Composable
private fun DamascusSubjectRows(
    subject: String,
    count: Int,
    topics: List<Pair<String, Int>>,
    onSubjectClick: () -> Unit,
    onTopicClick: (String?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LibCard(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            onClick = onSubjectClick
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    subject,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(sy.medpro.watani.data.tr("($count سؤال)"),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
        if (topics.isNotEmpty()) {
            DamascusTopicRow("كل أسئلة المادة", count) { onTopicClick(null) }
            topics.forEach { (topic, topicCount) ->
                DamascusTopicRow(topic, topicCount) { onTopicClick(topic) }
            }
        }
    }
}

@Composable
private fun DamascusTopicRow(name: String, count: Int, onClick: () -> Unit) {
    LibCard(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp).heightIn(min = 52.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(sy.medpro.watani.data.tr(name),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(sy.medpro.watani.data.tr("($count سؤال)"),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}
