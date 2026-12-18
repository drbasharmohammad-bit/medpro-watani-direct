@file:Suppress("LongMethod") // 1.2.85 new-feature UI/logic bundles; reviewed against detekt report.

package sy.medpro.watani.ui.medsearch

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import sy.medpro.watani.ui.theme.brandInk

/**
 * البحث بالعلامات داخل تبويب الأمراض النادرة: الطالب يكتب علامة
 * بالإنجليزية، يختارها من قاموس HPO، يجمع علاماته ثم يبحث بها
 * في Orphadata. الاختيار من القاموس لا كتابة حرة — حتى يصل
 * الخادم رمز HP دقيق لا نص تقريبي.
 */

private const val MIN_SIGN_QUERY = 3
private const val MAX_SIGNS = 6

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedSearchSignsPanel(onSearchSigns: (List<SignTerm>) -> Unit) {
    val scope = rememberCoroutineScope()
    var signQuery by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<SignTerm>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val chosen = remember { mutableStateListOf<SignTerm>() }

    fun lookupSigns() {
        val q = signQuery.trim()
        if (q.length < MIN_SIGN_QUERY) {
            message = "اكتب ثلاث حروف على الأقل من اسم العلامة بالإنجليزية."
            return
        }
        searching = true
        message = null
        scope.launch {
            val outcome = MedSearchApi.searchSigns(FirebaseAuth.getInstance().currentUser, q)
            searching = false
            when (outcome) {
                is MedSearchOutcome.Success -> {
                    suggestions = outcome.envelope.results
                        .filterNot { s -> chosen.any { it.id == s.id } }
                    if (suggestions.isEmpty()) message = "لا علامة بهذا الاسم في قاموس HPO."
                }
                is MedSearchOutcome.Failure ->
                    message = medSearchErrorText(outcome.error)
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(size = 20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(width = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(space = 12.dp)
        ) {
            Text(
                text = "ابحث بالعلامات",
                fontFamily = ThmanyahFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = brandInk()
            )
            Text(
                text = "أضف علامات الحالة من قاموس HPO ثم ابحث عن الأمراض النادرة التي تجمعها.",
                fontSize = 13.sp,
                lineHeight = 21.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = signQuery,
                    onValueChange = { signQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(text = "Sign, e.g. seizure") },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = brandInk(),
                            modifier = Modifier.clickable { lookupSigns() }
                        )
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { lookupSigns() }),
                    shape = RoundedCornerShape(size = 16.dp)
                )
            }
            if (searching) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = brandInk(),
                        modifier = Modifier.size(size = 18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(width = 10.dp))
                    Text(text = "جارٍ البحث في قاموس العلامات…", fontSize = 13.sp)
                }
            }
            message?.let {
                Text(text = it, fontSize = 13.sp, lineHeight = 20.sp, color = brandInk())
            }
            suggestions.forEach { sign ->
                SignSuggestionRow(sign = sign) {
                    if (chosen.size < MAX_SIGNS) {
                        chosen.add(sign)
                        suggestions = suggestions - sign
                        signQuery = ""
                    } else {
                        message = "ست علامات تكفي لبناء البحث."
                    }
                }
            }
            if (chosen.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(space = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(space = 8.dp)
                ) {
                    chosen.forEach { sign ->
                        ChosenSignChip(sign = sign) { chosen.remove(sign) }
                    }
                }
                Button(
                    onClick = { onSearchSigns(chosen.toList()) },
                    modifier = Modifier.fillMaxWidth().height(height = 50.dp),
                    shape = RoundedCornerShape(size = 16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary)
                ) {
                    Text(
                        text = "ابحث بهذه العلامات",
                        fontFamily = ThmanyahFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
            Text(
                text = "Source: HPO (Human Phenotype Ontology) · Orphadata",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
private fun SignSuggestionRow(sign: SignTerm, onAdd: () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onAdd() }
                .padding(vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = GoldAccent,
                modifier = Modifier.size(size = 20.dp)
            )
            Spacer(modifier = Modifier.width(width = 10.dp))
            Column(modifier = Modifier.weight(weight = 1f)) {
                Text(text = sign.name, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = sign.id,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@Composable
private fun ChosenSignChip(sign: SignTerm, onRemove: () -> Unit) {
    Card(
        shape = RoundedCornerShape(size = 999.dp),
        colors = CardDefaults.cardColors(containerColor = MaroonPrimary)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = sign.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = androidx.compose.ui.graphics.Color.White
            )
            Spacer(modifier = Modifier.width(width = 6.dp))
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                tint = GoldAccent,
                modifier = Modifier
                    .size(size = 16.dp)
                    .clickable { onRemove() }
            )
        }
    }
}

/** رسالة عربية واحدة لكل خطأ — تستخدمها الشاشة واللوحة معاً. */
fun medSearchErrorText(error: MedSearchError): String = when (error) {
    MedSearchError.Offline ->
        "لا يوجد اتصال الآن. تحقق من الإنترنت وحاول مجدداً — وبحوثك السابقة محفوظة على تلفونك."
    MedSearchError.NotSignedIn ->
        "يلزم تسجيل الدخول لاستخدام البحث الطبي العالمي."
    MedSearchError.NotDeployed ->
        "البحث الطبي العالمي لم يفعّل على الخادم بعد. حاول لاحقاً."
    MedSearchError.RateLimited ->
        "طلبات كثيرة الآن. انتظر قليلاً ثم حاول مجدداً."
    MedSearchError.Upstream ->
        "تعذر الوصول إلى المصدر العالمي الآن. حاول مجدداً بعد قليل."
}
