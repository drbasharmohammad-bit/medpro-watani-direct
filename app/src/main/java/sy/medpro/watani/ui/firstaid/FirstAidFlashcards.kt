package sy.medpro.watani.ui.firstaid

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.medpro.watani.data.FirstAidGlossaryDto
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily

/**
 * Flashcard player (merge phase 5): tap to flip, then self-grade —
 * «أعرفها» advances the card on the packs' own repetition ladder,
 * «لا أعرفها» lapses it to 1 day, both through [FirstAidSrs]. Used
 * for a unit's full deck and for the section's due-today review
 * (cards grouped from every unit via FirstAidSrs.dueKeysAll).
 * [onDeckFinished] fires once when the last card is graded.
 */
@Composable
fun FirstAidFlashcardsPlayer(
    title: String,
    cards: List<FaDeckCard>,
    // 1.2.75 universal resume: when non-null, the card index is
    // saved on every grade and restored on re-entry (a unit deck
    // passes "unit:<unitId>"). Null keeps the old start-at-zero
    // behaviour — the due review passes none, because its list
    // is rebuilt from today's due set.
    resumeKey: String? = null,
    onClose: () -> Unit,
    onDeckFinished: () -> Unit = {}
) {
    val context = LocalContext.current
    var index by remember(cards, resumeKey) {
        val saved = resumeKey?.let { FirstAidExerciseResume.flashcardIndex(context, it) } ?: 0
        mutableIntStateOf(saved.coerceIn(0, (cards.size - 1).coerceAtLeast(0)))
    }
    var flipped by remember(cards) { mutableStateOf(false) }
    var finished by remember(cards) { mutableStateOf(false) }

    fun grade(correct: Boolean) {
        val card = cards[index]
        FirstAidSrs.recordReview(context, card.unitId, card.cardIndex, correct = correct)
        if (index < cards.lastIndex) {
            val next = index + 1
            index = next
            flipped = false
            if (resumeKey != null) {
                FirstAidExerciseResume.recordFlashcardIndex(context, resumeKey, next)
            }
        } else {
            finished = true
            if (resumeKey != null) {
                FirstAidExerciseResume.clearFlashcardIndex(context, resumeKey)
            }
            onDeckFinished()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(faReadingBackground())) {
        FaScreenHeader(
            title = title,
            subtitle = if (cards.isEmpty()) null else "البطاقة ${minOf(index + 1, cards.size)} من ${cards.size}",
            onBack = onClose
        )
        when {
            cards.isEmpty() -> Text(sy.medpro.watani.data.tr("لا بطاقات مستحقة الآن — أحسنت. ستظهر هنا البطاقات عند استحقاقها."),
                fontFamily = NotoSansArabicFontFamily, fontSize = 13.5.sp,
                color = faMuted(), modifier = Modifier.padding(top = 12.dp)
            )
            finished -> FaDeckFinishedBlock(count = cards.size, onClose = onClose)
            else -> FaDeckCardBlock(
                FaDeckCardFacts(
                    card = cards[index],
                    index = index,
                    total = cards.size,
                    flipped = flipped,
                    onFlip = { flipped = !flipped },
                    onGrade = { correct -> grade(correct) }
                )
            )
        }
    }
}

/** The deck-finished block (batch 5.7 extraction, verbatim). */
@Composable
private fun FaDeckFinishedBlock(count: Int, onClose: () -> Unit) {
    FaCard(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(sy.medpro.watani.data.tr("انتهت مراجعة البطاقات"),
                fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 16.sp, color = faHeading()
            )
            Text(sy.medpro.watani.data.tr("راجعت $count بطاقة — جُدولت كل بطاقة على سلّم التكرار الخاص بالكورس."),
                fontFamily = NotoSansArabicFontFamily, fontSize = 13.sp, color = faMuted()
            )
        }
    }
    FaPrimaryButton(
        text = "عودة",
        modifier = Modifier.padding(top = 12.dp),
        onClick = onClose
    )
}

/** The active-card block's inputs (batch 5.7 detekt cure:
 * §3.1(P) parameter-object grouping for [FaDeckCardBlock]). */
private data class FaDeckCardFacts(
    val card: FaDeckCard,
    val index: Int,
    val total: Int,
    val flipped: Boolean,
    val onFlip: () -> Unit,
    val onGrade: (Boolean) -> Unit
)

/** The active-card block: progress, flip card and grade row
 * (batch 5.7 extraction, verbatim). */
@Composable
private fun FaDeckCardBlock(facts: FaDeckCardFacts) {
    // Tablet 1.2.75: the flip card (and its progress bar and grade
    // row) is capped at 640 dp and centred — one card no longer
    // stretches across an 880 dp reading column.
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
    FaProgressBar(
        fraction = (facts.index + 1).toFloat() / facts.total.toFloat(),
        gold = true,
        modifier = Modifier.padding(top = 6.dp)
    )
    FaCard(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        onClick = facts.onFlip
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FaChip(
                if (facts.flipped) "الإجابة" else "السؤال — انقر لقلب البطاقة",
                faGoldTint(), faGoldText()
            )
            Text(
                if (facts.flipped) facts.card.back else facts.card.front,
                fontFamily = NotoSansArabicFontFamily,
                fontSize = 16.sp, lineHeight = 28.sp, color = faInk()
            )
        }
    }
    if (facts.flipped) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FaGradeButton(
                text = "لا أعرفها",
                container = faRedTint(), fg = faRedText(),
                modifier = Modifier.weight(1f)
            ) { facts.onGrade(false) }
            FaGradeButton(
                text = "أعرفها",
                container = faGreenTint(), fg = faGreenText(),
                modifier = Modifier.weight(1f)
            ) { facts.onGrade(true) }
        }
    }
    }
    }
}

@Composable
private fun FaGradeButton(
    text: String,
    container: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = container
    ) {
        Text(sy.medpro.watani.data.tr(text), fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 14.sp, color = fg,
            modifier = Modifier.padding(vertical = 12.dp),
            textAlign = TextAlign.Center
        )
    }
}

/** Unit glossary screen: Arabic term, English term, note. */
@Composable
fun FirstAidGlossaryScreen(
    title: String,
    glossary: List<FirstAidGlossaryDto>,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(faReadingBackground())) {
        FaScreenHeader(title = sy.medpro.watani.data.tr("قاموس الوحدة"), subtitle = title, onBack = onClose)
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(glossary) { _, term ->
                FaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                term.ar.orEmpty(),
                                fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                                fontSize = 14.sp, color = faAccentText()
                            )
                            if (!term.en.isNullOrBlank()) {
                                Text(
                                    term.en,
                                    fontFamily = NotoSansArabicFontFamily,
                                    fontSize = 12.5.sp, color = faMuted()
                                )
                            }
                        }
                        if (!term.note.isNullOrBlank()) {
                            Text(
                                term.note,
                                fontFamily = NotoSansArabicFontFamily,
                                fontSize = 12.3.sp, lineHeight = 20.sp, color = faInk()
                            )
                        }
                    }
                }
            }
            if (glossary.isEmpty()) {
                item {
                    Text(sy.medpro.watani.data.tr("لا مصطلحات في قاموس هذه الوحدة."),
                        fontFamily = NotoSansArabicFontFamily, fontSize = 13.sp, color = faMuted()
                    )
                }
            }
        }
    }
}
