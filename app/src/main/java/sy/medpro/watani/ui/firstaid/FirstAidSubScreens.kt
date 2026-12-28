package sy.medpro.watani.ui.firstaid

import android.os.ParcelFileDescriptor
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfiumCore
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import sy.medpro.watani.ui.CenteredContent
import sy.medpro.watani.ui.WidthBreakpoints
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sy.medpro.watani.data.FirstAidBanksDto
import sy.medpro.watani.data.FirstAidIntegrationDto
import sy.medpro.watani.data.WataniRepository
import sy.medpro.watani.ui.theme.NotoKufiFontFamily
import sy.medpro.watani.ui.theme.NotoSansArabicFontFamily
import java.io.File

// ---------------------------------------------------------------------
// Integration layer screen: the 157 links + the sessions.
// ---------------------------------------------------------------------

@Composable
internal fun FaIntegrationScreen(
    integration: FirstAidIntegrationDto?,
    unitTitleOf: (Int, String) -> String?,
    onBack: () -> Unit,
    onOpenUnit: (Int, String) -> Unit,
    onOpenLinkedUnit: (Int, String) -> Unit
) {
    CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
    Column(modifier = Modifier.fillMaxSize().background(faScreenBackground())) {
        FaScreenHeader(
            title = sy.medpro.watani.data.tr("طبقة التكامل"),
            subtitle = sy.medpro.watani.data.tr("روابط مواضيع موثّقة بين الكتابين — وجلسات التكامل للمفعّلين بالكود"),
            onBack = onBack
        )
        if (integration == null) {
            Text(sy.medpro.watani.data.tr("تعذّر تحميل طبقة التكامل."),
                fontFamily = NotoSansArabicFontFamily, fontSize = 13.sp, color = faMuted(),
                modifier = Modifier.padding(top = 12.dp)
            )
            return@Column
        }
        val sessions1 = integration.integrationSessions?.step1.orEmpty()
        val sessions2 = integration.integrationSessions?.step2.orEmpty()
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            faIntegrationSessionItems(sessions1, sessions2, unitTitleOf, onOpenUnit)
            item {
                Text(sy.medpro.watani.data.tr("روابط المواضيع (${integration.links.orEmpty().size})"),
                    fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp, color = faHeading(),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            val links = integration.links.orEmpty()
            items(links.size) { i ->
                FaIntegrationLinkCard(links[i], unitTitleOf, onOpenLinkedUnit)
            }
            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }
    }
}

@Composable
internal fun FaSessionRow(stepLabel: String, id: String, title: String?, onClick: () -> Unit) {
    FaCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FaChip(stepLabel, faGoldTint(), faGoldText())
            Text(
                title ?: id,
                fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 13.sp, color = faHeading(),
                modifier = Modifier.weight(1f)
            )
            Text(
                id, fontFamily = NotoSansArabicFontFamily,
                fontSize = 11.sp, color = faMuted()
            )
        }
    }
}

@Composable
internal fun FaUnitLinkRow(step: Int, title: String, onClick: () -> Unit) {
    val isStep1 = step == 1
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isStep1) faChipCodeBg() else faGoldTint())
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (isStep1) FaColors.Maroon else FaColors.GoldText)
                .padding(horizontal = 9.dp, vertical = 3.dp)
        ) {
            Text(sy.medpro.watani.data.tr("Step $step"),
                fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp, color = Color.White
            )
        }
        Text(sy.medpro.watani.data.tr(title),
            fontFamily = NotoSansArabicFontFamily, fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp, lineHeight = 19.sp,
            color = if (isStep1) faCodeText() else faGoldText(),
            modifier = Modifier.weight(1f)
        )
    }
}

// ---------------------------------------------------------------------
// Printed banks list + due review.
// ---------------------------------------------------------------------

@Composable
internal fun FaBanksList(
    banks: FirstAidBanksDto?,
    onBack: () -> Unit,
    onOpenTest: (Int) -> Unit
) {
    CenteredContent(maxWidth = WidthBreakpoints.READING_MAX) {
    Column(modifier = Modifier.fillMaxSize().background(faScreenBackground())) {
        FaScreenHeader(
            title = sy.medpro.watani.data.tr("بنوك الكتاب المطبوعة — Step 2"),
            subtitle = sy.medpro.watani.data.tr("خمسة اختبارات كما هي مطبوعة — الأسئلة بلا مفتاح مطبوع تُعرض بلا تصحيح آلي"),
            onBack = onBack
        )
        val tests = banks?.tests.orEmpty()
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            items(tests.size) { i ->
                val test = tests[i]
                val unkeyed = test.questions.orEmpty().count { it.key.isNullOrBlank() }
                FaCard(modifier = Modifier.fillMaxWidth(), onClick = { onOpenTest(i) }) {
                    Column(
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            test.test ?: "اختبار ${i + 1}",
                            fontFamily = NotoKufiFontFamily, fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp, color = faHeading()
                        )
                        Text(sy.medpro.watani.data.tr("${test.questions.orEmpty().size} سؤالًا · صفحات ${isolateLtrRun(test.sourcePages ?: "—")}" +
                                if (unkeyed > 0) " · $unkeyed بلا مفتاح مطبوع" else ""),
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
}

/** Due-today review: groups every due FirstAidSrs key by unit, loads
 * those units' packages, and plays the due cards as one deck. */
@Composable
internal fun FaDueReview(
    repo: WataniRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var deck by remember { mutableStateOf<List<FaDeckCard>?>(null) }
    LaunchedEffect(Unit) {
        val dueKeys = FirstAidSrs.dueKeysAll(context)
        val byUnit = dueKeys.mapNotNull { key ->
            val unitId = key.substringBefore('#')
            val idx = key.substringAfter('#').toIntOrNull() ?: return@mapNotNull null
            unitId to idx
        }.groupBy({ it.first }, { it.second })
        val cards = mutableListOf<FaDeckCard>()
        for ((unitId, indices) in byUnit) {
            val step = if (unitId.startsWith("FA2-")) 2 else 1
            val pack = repo.getFirstAidUnit(step, unitId) ?: continue
            val flashcards = pack.flashcards.orEmpty()
            for (i in indices.sorted()) {
                val card = flashcards.getOrNull(i) ?: continue
                cards += FaDeckCard(unitId, i, card.front.orEmpty(), card.back.orEmpty())
            }
        }
        deck = cards
    }
    val cards = deck
    if (cards == null) {
        Column(modifier = Modifier.fillMaxSize().background(faScreenBackground())) {
            FaScreenHeader(title = sy.medpro.watani.data.tr("مراجعة المستحق اليوم"), onBack = onBack)
            Box(
                modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator(color = faAccentText()) }
        }
    } else {
        FirstAidFlashcardsPlayer(
            title = sy.medpro.watani.data.tr("مراجعة المستحق اليوم"),
            cards = cards,
            onClose = onBack
        )
    }
}

/**
 * Booklet integrity probe (1.2.37): opens [file] on the IO
 * dispatcher and returns null only when it parses with at
 * least one page. Any failure returns the REAL reason as
 * "ExceptionClass: message" for the caller's error path.
 * Every handle is closed on every path.
 *
 * 1.2.52: the probe's engine is PDFium — the reader's own
 * engine — so "valid" means exactly "the reader can open
 * this booklet". One armor exception: if the PDFium native
 * library itself cannot load (an Error, not an Exception —
 * e.g. a broken native build), the probe falls back to the
 * platform PdfRenderer instead of condemning every booklet
 * on the device for an engine outage; a genuine PDFium parse
 * failure (an Exception) is reported as-is, never masked by
 * the fallback.
 */
internal suspend fun validateFaPdfFile(file: File): String? = withContext(Dispatchers.IO) {
    if (!file.exists() || file.length() == 0L) {
        return@withContext "الملف غير موجود على الجهاز أو فارغ"
    }
    // بوابة PDFium العالمية (1.2.54): حتى فحص الصلاحية هذا
    // نداء أصلي — يمرّ بالبوابة نفسها حتى لا يتقاطع مع رسم أو
    // مشي نصي جارٍ بقسم آخر (فساد الكومة الموثق بـPdfiumGate).
    val pdfiumResult = runCatching {
        sy.medpro.watani.data.PdfiumGate.run {
            var fd: ParcelFileDescriptor? = null
            var doc: PdfDocument? = null
            try {
                fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                doc = PdfiumCore().newDocument(fd)
                if (doc.getPageCount() > 0) {
                    null
                } else {
                    "PDFium: الملف بلا صفحات (pageCount = 0)"
                }
            } finally {
                try { doc?.close() } catch (_: Exception) {}
                try { fd?.close() } catch (_: Exception) {}
            }
        }
    }
    pdfiumResult.fold(
        onSuccess = { it },
        onFailure = { failure ->
            if (failure is Exception) {
                "${failure.javaClass.simpleName}: " +
                    (failure.message ?: "خطأ غير معروف أثناء فتح ملف PDF")
            } else {
                validateFaPdfFileWithPlatformRenderer(file)
            }
        }
    )
}
