@file:Suppress("LongMethod", "MagicNumber", "CyclomaticComplexMethod", "TooGenericExceptionCaught")

package sy.medpro.watani.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.QuestionSearchIndex
import sy.medpro.watani.data.QuestionSearchHit
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.data.ensureQuestionSearchIndex
import sy.medpro.watani.data.tr
import sy.medpro.watani.ui.SlimSubBar
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.studySurface
import sy.medpro.watani.ui.theme.successInk

/**
 * «بحث الأسئلة» من اللوحة الجانبية (1.2.114): بحث FTS5 أوفلاين
 * في نص الأسئلة المحمّلة على الجهاز فقط، بتطبيع عربي وترتيب
 * بالصلة. النقرة تفتح السؤال بخياراته وإجابته وشرحه.
 */
@Composable
fun QuestionSearchScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { WataniRepository(context) }
    val index = remember { QuestionSearchIndex(context) }
    var indexedCount by remember { mutableIntStateOf(-1) }
    // 1.2.116: فشل بناء الفهرس حالة ظاهرة مع إعادة محاولة —
    // كان أي استثناء يترك indexedCount=-1 ودوّاراً أبدياً.
    var indexFailed by remember { mutableStateOf(false) }
    var indexRetry by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<QuestionSearchHit>>(emptyList()) }
    var opened by remember { mutableStateOf<QuestionSearchHit?>(null) }

    LaunchedEffect(indexRetry) {
        indexFailed = false
        indexedCount = -1
        indexedCount = try {
            ensureQuestionSearchIndex(repo, index)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            indexFailed = true
            -1
        }
    }
    LaunchedEffect(query, indexedCount) {
        if (indexedCount < 0 || query.isBlank()) {
            hits = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        hits = withContext(Dispatchers.IO) { index.search(query) }
    }

    // 1.2.115: الرجوع من سؤال مفتوح يعود لنتائج البحث
    // خطوة واحدة (واجهة ونظاماً) — كان يخرج من البحث كله.
    val stepBack: () -> Unit = {
        if (opened != null) opened = null else onBack()
    }
    androidx.activity.compose.BackHandler(enabled = opened != null) {
        opened = null
    }
    Column(Modifier.fillMaxSize()) {
        SlimSubBar(onBack = stepBack) {
            Text(tr("بحث الأسئلة"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text(tr("ابحث في الأسئلة المحمّلة…"), fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = brandInk()) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = tr("مسح البحث")) } }
                } else null,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            when {
                indexFailed -> {
                    Text(
                        tr("تعذّر بناء فهرس البحث — حاول مجدداً."),
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { indexRetry++ }) {
                        Text(tr("إعادة المحاولة"))
                    }
                }
                indexedCount < 0 -> {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(tr("يُبنى فهرس البحث من الأسئلة المحمّلة…"), fontSize = 13.sp)
                }
                indexedCount == 0 -> Text(
                    tr("لا أسئلة محمّلة بعد — حمّل مادة أولاً ثم ابحث فيها أوفلاين."),
                    fontSize = 13.sp
                )
                query.isBlank() -> Text(
                    tr("الفهرس جاهز: $indexedCount سؤالاً محمّلاً على جهازك."),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                hits.isEmpty() -> Text(tr("لا نتائج مطابقة في الأسئلة المحمّلة."), fontSize = 13.sp)
                else -> Text(
                    tr("${hits.size} نتيجة مرتبة بالصلة"),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        val current = opened
        if (current != null) {
            QuestionSearchHitDetail(current) { opened = null }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
                items(hits) { hit ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = studySurface()),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                            .clickable { opened = hit }
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                listOf(hit.doc.subject, hit.doc.topic)
                                    .filter { it.isNotBlank() }.joinToString(" • "),
                                fontSize = 12.sp,
                                color = brandInk(),
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(hit.doc.text, fontSize = 14.sp, maxLines = 4)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionSearchHitDetail(hit: QuestionSearchHit, onClose: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text(
                listOf(hit.doc.subject, hit.doc.topic).filter { it.isNotBlank() }.joinToString(" • "),
                fontSize = 12.sp, color = brandInk(), fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(hit.doc.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(12.dp))
            hit.doc.options.forEachIndexed { i, option ->
                val correct = i == hit.doc.correctIndex
                Card(
                    colors = CardDefaults.cardColors(containerColor = studySurface()),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Text(
                        (if (correct) "✓ " else "") + option,
                        fontSize = 14.sp,
                        color = if (correct) successInk() else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (correct) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            if (hit.doc.explanation.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(tr("الشرح"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = brandInk())
                Spacer(Modifier.height(4.dp))
                Text(hit.doc.explanation, fontSize = 14.sp)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                tr("عودة للنتائج"),
                fontSize = 14.sp, color = brandInk(), fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onClose() }.padding(8.dp)
            )
        }
    }
}
