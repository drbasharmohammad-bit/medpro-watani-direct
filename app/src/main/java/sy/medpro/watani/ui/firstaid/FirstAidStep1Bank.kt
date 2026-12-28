package sy.medpro.watani.ui.firstaid

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.Step1BankIndexDto
import sy.medpro.watani.data.Step1BankQuestionDto
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

/** Pill shape (full-round) for the bank language toggle chips. */
private const val FA_LANG_CHIP_SHAPE_PERCENT = 50

/**
 * Step 1 practice bank home (1.2.63): independent per-subject blocks;
 * unit-linked practice opens from inside each course unit instead.
 * Lives in its own file so FirstAidSectionScreen stays within the
 * detekt per-file function budget.
 */
@Composable
fun FaStep1BankHome(
    index: Step1BankIndexDto?,
    langAr: Boolean,
    onToggleLang: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenSubject: (String, String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(faScreenBackground())) {
        FaScreenHeader(
            title = sy.medpro.watani.data.tr("بنك الأسئلة الأصلي — Step 1"),
            subtitle = sy.medpro.watani.data.tr("${index?.total ?: 0} سؤالًا — بنوك مستقلة حسب المواد، والتدريب المرتبط بالوحدات من داخل كل وحدة"),
            onBack = onBack
        )
        FaBankLangToggle(langAr = langAr, onToggleLang = onToggleLang)
        val subjects = index?.subjects.orEmpty()
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            items(subjects.size) { i ->
                val meta = subjects[i]
                FaCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenSubject(meta.code ?: "", meta.nameEn ?: "") }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            meta.nameEn ?: meta.code ?: "",
                            fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp, color = faHeading()
                        )
                        Text(sy.medpro.watani.data.tr("${meta.count ?: 0} سؤالًا"),
                            fontFamily = NotoSansArabicFontFamily,
                            fontSize = 11.8.sp, color = faMuted()
                        )
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
}

/** AR/EN display toggle for the Step 1 bank (Davidson model): the
 * student reads each question in the language they prefer. */
@Composable
private fun FaBankLangToggle(langAr: Boolean, onToggleLang: (Boolean) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 10.dp)
    ) {
        listOf(false to "English", true to "العربية").forEach { (ar, label) ->
            val selected = langAr == ar
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(FA_LANG_CHIP_SHAPE_PERCENT))
                    .background(if (selected) faGoldTint() else faChipCodeBg())
                    .clickable { onToggleLang(ar) }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(sy.medpro.watani.data.tr(label),
                    fontFamily = NotoSansArabicFontFamily,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 12.5.sp,
                    color = if (selected) faGoldText() else faMuted()
                )
            }
        }
    }
}


// ---------------------------------------------------------------------
// Step 1 practice bank (1.2.63): subject blocks + display language.
// The bank is bilingual in one record set (the Davidson two-track
// model): the toggle picks the language the whole quiz renders in.
// ---------------------------------------------------------------------

/** The Step 1 bank mirrors the current UWorld Step 1 edition (1.2.63). */
internal const val STEP1_BANK_YEAR = 2026

internal val BANK_LABELS_EN = listOf("A", "B", "C", "D", "E", "F", "G", "H")
internal val BANK_LABELS_AR = listOf("أ", "ب", "ج", "د", "هـ", "و", "ز", "ح")

/** One Step 1 bank record in the chosen display language. The key is
 * carried as a 0-based number, which the quiz key resolver accepts for
 * every label set. Arabic falls back to the English field when a
 * translation field is absent. */
internal fun Step1BankQuestionDto.toBankQuestionDto(ar: Boolean): QuestionDto {
    val correctIdx = ((correct ?: 1) - 1).coerceAtLeast(0)
    return if (ar) {
        val opts = optionsAr?.takeIf { it.isNotEmpty() } ?: optionsEn.orEmpty()
        QuestionDto(
            id = id,
            text = stemAr?.takeIf { it.isNotBlank() } ?: stemEn,
            options = opts,
            optionLabels = BANK_LABELS_AR.take(opts.size),
            correct = correctIdx,
            correctIndices = null,
            explanation = explanationAr?.takeIf { it.isNotBlank() } ?: explanationEn,
            years = listOf(STEP1_BANK_YEAR),
            source = "UWorld Step 1",
            session = null,
            topics = null,
            free = false
        )
    } else {
        val opts = optionsEn.orEmpty()
        QuestionDto(
            id = id,
            text = stemEn,
            options = opts,
            optionLabels = BANK_LABELS_EN.take(opts.size),
            correct = correctIdx,
            correctIndices = null,
            explanation = explanationEn,
            years = listOf(STEP1_BANK_YEAR),
            source = "UWorld Step 1",
            session = null,
            topics = null,
            free = false
        )
    }
}

internal fun Step1BankQuestionDto.toEnrichDto(): UworldEnrichDto =
    UworldEnrichDto(stats = stats, images = images)
