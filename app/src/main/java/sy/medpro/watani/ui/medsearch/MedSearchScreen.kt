package sy.medpro.watani.ui.medsearch

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import sy.medpro.watani.ui.drawer.DrawerScreenScaffold
import sy.medpro.watani.ui.theme.GoldAccent
import sy.medpro.watani.ui.theme.MaroonPrimary
import sy.medpro.watani.ui.theme.ThmanyahFontFamily
import sy.medpro.watani.ui.theme.brandInk
import sy.medpro.watani.ui.theme.featuredCardBackground

/**
 * «بحث طبي عالمي» — شاشة الدخول العامة الوحيدة لهذه الميزة.
 * المنسق يربطها بالتنقل (الدرج/الرئيسية)؛ هنا لا لمس لـ
 * MainActivity ولا الدرج.
 *
 * ثلاثة تبويبات بمحتوى إنجليزي من مصادره: أدوية (DailyMed +
 * openFDA)، أبحاث (Europe PMC)، أمراض نادرة (Orphadata، بالاسم
 * أو بعلامات HPO). الطلبات عبر بوابة watani-api المصادقة مع
 * كاش خادم، وآخر نتائج الطالب محفوظة على تلفونه للأوفلاين.
 */

internal sealed interface MedSearchPhase {
    data object Idle : MedSearchPhase
    data object Loading : MedSearchPhase
    data class Drugs(val results: List<DrugResult>, val fromPhoneCache: Boolean) : MedSearchPhase
    data class Research(val results: List<ResearchResult>, val fromPhoneCache: Boolean) : MedSearchPhase
    data class Rare(val results: List<RareResult>, val fromPhoneCache: Boolean) : MedSearchPhase
    data class Failed(val error: MedSearchError) : MedSearchPhase
}

internal class MedSearchState {
    var tab by mutableStateOf(MedSearchTab.DRUGS)
    var query by mutableStateOf("")
    var rareBySigns by mutableStateOf(false)
    var phase by mutableStateOf<MedSearchPhase>(MedSearchPhase.Idle)
    var history by mutableStateOf<List<MedSearchHistoryEntry>>(emptyList())
}

@Composable
fun MedSearchScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { MedSearchState() }
    LaunchedEffect(Unit) { state.history = MedSearchCache.history(context) }

    DrawerScreenScaffold(title = "بحث طبي عالمي", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(space = 16.dp)
        ) {
            Text(
                text = "ابحث بالإنجليزية في مراجع العالم الطبية المفتوحة: نشرات أدوية، أبحاث حديثة، وأمراض نادرة — مع مصدر كل نتيجة.",
                fontSize = 14.sp,
                lineHeight = 23.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
            )
            MedSearchTabs(state = state)
            if (state.tab == MedSearchTab.RARE) {
                RareModeToggle(state = state)
            }
            if (state.tab == MedSearchTab.RARE && state.rareBySigns) {
                MedSearchSignsPanel { signs ->
                    runSignsSearch(state, scope, context, signs)
                }
            } else {
                MedSearchField(state = state) {
                    runNameSearch(state, scope, context, state.tab, state.query)
                }
            }
            MedSearchPhaseBody(state = state, scope = scope, context = context)
        }
    }
}

@Composable
private fun MedSearchTabs(state: MedSearchState) {
    val icons = mapOf(
        MedSearchTab.DRUGS to Icons.Default.Medication,
        MedSearchTab.RESEARCH to Icons.Default.Science,
        MedSearchTab.RARE to Icons.Default.Biotech
    )
    Row(horizontalArrangement = Arrangement.spacedBy(space = 10.dp)) {
        MedSearchTab.entries.forEach { tab ->
            TabPill(
                title = tab.titleAr,
                icon = icons.getValue(tab),
                selected = state.tab == tab,
                modifier = Modifier.weight(weight = 1f)
            ) {
                state.tab = tab
                state.phase = MedSearchPhase.Idle
            }
        }
    }
}

@Composable
private fun TabPill(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val container = if (selected) MaroonPrimary else MaterialTheme.colorScheme.surface
    val content = if (selected) Color.White else brandInk()
    Card(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(size = 18.dp),
        colors = CardDefaults.cardColors(containerColor = container),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) GoldAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(space = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) GoldAccent else content,
                modifier = Modifier.size(size = 24.dp)
            )
            Text(
                text = title,
                fontFamily = ThmanyahFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = content
            )
        }
    }
}

@Composable
private fun RareModeToggle(state: MedSearchState) {
    Row(horizontalArrangement = Arrangement.spacedBy(space = 10.dp)) {
        ModeChip(title = "بالاسم", selected = !state.rareBySigns, modifier = Modifier.weight(weight = 1f)) {
            state.rareBySigns = false
            state.phase = MedSearchPhase.Idle
        }
        ModeChip(title = "بالعلامات", selected = state.rareBySigns, modifier = Modifier.weight(weight = 1f)) {
            state.rareBySigns = true
            state.phase = MedSearchPhase.Idle
        }
    }
}

@Composable
private fun ModeChip(title: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .background(
                color = if (selected) featuredCardBackground() else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(size = 999.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            fontFamily = ThmanyahFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = brandInk()
        )
    }
}

@Composable
private fun MedSearchField(state: MedSearchState, onSearch: () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { state.query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(text = state.tab.hintEn) },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = brandInk(),
                    modifier = Modifier.clickable { onSearch() }
                )
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            shape = RoundedCornerShape(size = 18.dp)
        )
    }
}
