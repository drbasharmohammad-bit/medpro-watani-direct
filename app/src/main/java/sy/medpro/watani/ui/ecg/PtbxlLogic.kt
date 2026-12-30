@file:Suppress("TooManyFunctions", "ReturnCount", "MagicNumber") // 1.2.85 new-feature UI/logic bundles; reviewed against detekt report.

package sy.medpro.watani.ui.ecg

import sy.medpro.watani.data.PtbxlDiagnosisDto
import sy.medpro.watani.data.PtbxlEnvelope
import sy.medpro.watani.data.PtbxlStripDto
import kotlin.random.Random

/**
 * Pure logic of the PTB-XL real-strip trainer (no Android imports,
 * unit-tested off-device): graded session selection, plausible
 * same-category distractors, and the R-peak markers shown after
 * answering. The correct answer is always the strip's documented
 * dataset diagnosis; distractors are other diagnoses of the pack,
 * never invented labels.
 */

internal const val PTBXL_ROUNDS = 10
internal const val PTBXL_OPTION_COUNT = 4
private const val PTBXL_MIN_LEVEL = 1
private const val PTBXL_MAX_LEVEL = 3

internal data class PtbxlQuestion(
    val strip: PtbxlStripDto,
    val correct: PtbxlDiagnosisDto,
    val options: List<PtbxlDiagnosisDto>
)

/**
 * Picks one session of strips: filtered to [level] when given
 * (1..3), otherwise mixed and ordered easy-to-hard so a session
 * climbs. No strip repeats inside a session; diagnoses repeat as
 * little as the pool allows (round-robin over shuffled codes).
 */
internal fun ptbxlSessionStrips(
    envelope: PtbxlEnvelope,
    level: Int?,
    rounds: Int = PTBXL_ROUNDS,
    random: Random = Random.Default
): List<PtbxlStripDto> {
    val pool = envelope.usableStrips().filter { strip ->
        level == null || (strip.level ?: PTBXL_MIN_LEVEL) == level
    }
    if (pool.isEmpty() || rounds <= 0) return emptyList()
    val byCode = pool.groupBy { it.code }
        .mapValues { (_, strips) -> strips.shuffled(random).toMutableList() }
    val codes = byCode.keys.shuffled(random)
    val picked = ArrayList<PtbxlStripDto>(rounds)
    while (picked.size < rounds && byCode.values.any { it.isNotEmpty() }) {
        for (code in codes) {
            val queue = byCode[code] ?: continue
            if (queue.isNotEmpty() && picked.size < rounds) {
                picked.add(queue.removeAt(0))
            }
        }
    }
    return if (level == null) {
        picked.sortedBy { it.level ?: PTBXL_MIN_LEVEL }
    } else {
        picked
    }
}

/** Builds the four options for [strip]: the documented diagnosis
 * plus three distractors, same category first (the plausible
 * confusions), then the rest of the pack. */
internal fun ptbxlQuestion(
    envelope: PtbxlEnvelope,
    strip: PtbxlStripDto,
    random: Random = Random.Default
): PtbxlQuestion? {
    val correct = envelope.diagnosis(strip.code) ?: return null
    val others = (envelope.diagnoses ?: emptyList())
        .filter { it.code != null && it.code != correct.code }
    val sameCategory = others.filter { it.category == correct.category }
    val rest = others.filter { it.category != correct.category }
    val distractors = (sameCategory.shuffled(random) + rest.shuffled(random))
        .take(PTBXL_OPTION_COUNT - 1)
    if (distractors.isEmpty()) return null
    return PtbxlQuestion(
        strip = strip,
        correct = correct,
        options = (listOf(correct) + distractors).shuffled(random)
    )
}

/**
 * 1.2.89 (المالك عالق على 312): الحزمة الأكبر تفوز دائماً.
 * المدمجة 312/16 كانت تظهر لأن المانيفست لم يحمل مدخل
 * ecg_ptbxl.json أصلاً حتى 2026-12-19، ففشل التنزيل صامتاً
 * وبقيت المدمجة. بعد نشر حزمة 1000/26 خادمياً: أي نسخة منزّلة
 * أكبر تحل محل المدمجة/الأقدم فور وصولها، ولا نسخة أصغر
 * ترجع بالعدد للوراء أبداً.
 */
internal fun ptbxlPreferLarger(
    current: PtbxlEnvelope?,
    candidate: PtbxlEnvelope?
): PtbxlEnvelope? = when {
    candidate == null -> current
    current == null -> candidate
    candidate.usableStrips().size >= current.usableStrips().size -> candidate
    else -> current
}

/** Levels actually present in the pack, ascending (for the chips). */
internal fun ptbxlLevels(envelope: PtbxlEnvelope): List<Int> =
    envelope.usableStrips()
        .mapNotNull { it.level }
        .filter { it in PTBXL_MIN_LEVEL..PTBXL_MAX_LEVEL }
        .distinct()
        .sorted()

private const val PEAK_THRESHOLD_FRACTION = 0.55
private const val PEAK_MIN_MICROVOLTS = 300
private const val PEAK_PERCENTILE = 0.95
private const val PEAK_REFRACTORY_FRACTION = 0.4

/**
 * R-peak sample indices of a rhythm lead, for the post-answer
 * markers: adaptive threshold (55% of the 95th positive percentile,
 * floored at 300 µV), local maxima, 400 ms refractory keeping the
 * taller peak. Honest automation — the UI labels these as
 * machine-detected peaks, and RR intervals are plain arithmetic
 * on them.
 */
internal fun ptbxlRPeaks(samples: List<Int>, fs: Int): List<Int> {
    if (samples.size < 3 || fs <= 0) return emptyList()
    val positives = samples.filter { it > 0 }.sorted()
    if (positives.isEmpty()) return emptyList()
    val p95 = positives[(positives.size * PEAK_PERCENTILE).toInt()
        .coerceIn(0, positives.lastIndex)]
    val threshold = maxOf(PEAK_MIN_MICROVOLTS, (p95 * PEAK_THRESHOLD_FRACTION).toInt())
    val refractory = (fs * PEAK_REFRACTORY_FRACTION).toInt().coerceAtLeast(1)
    val peaks = ArrayList<Int>()
    for (i in 1 until samples.lastIndex) {
        val value = samples[i]
        if (value < threshold || value < samples[i - 1] || value < samples[i + 1]) {
            continue
        }
        val last = peaks.lastOrNull()
        when {
            last == null || i - last >= refractory -> peaks.add(i)
            value > samples[last] -> peaks[peaks.lastIndex] = i
        }
    }
    return peaks
}

private val MARKER_LEAD_CANDIDATES = listOf("II", "V5", "I")

/**
 * The lead whose R peaks are marked after answering: lead II
 * normally, but a near-flat II in some records would mark nothing
 * (or worse, T waves), so the candidate with the most detected
 * peaks wins and its label is shown on the strip.
 */
internal fun ptbxlMarkerLead(
    samplesByLead: Map<String, List<Int>>,
    fs: Int
): Pair<String, List<Int>> {
    var bestLead = "II"
    var bestPeaks: List<Int> = emptyList()
    for (lead in MARKER_LEAD_CANDIDATES) {
        val peaks = ptbxlRPeaks(samplesByLead[lead] ?: emptyList(), fs)
        if (peaks.size > bestPeaks.size) {
            bestLead = lead
            bestPeaks = peaks
        }
    }
    return bestLead to bestPeaks
}

/** RR intervals in milliseconds between consecutive peaks. */
internal fun ptbxlRrMs(peaks: List<Int>, fs: Int): List<Int> {
    if (fs <= 0) return emptyList()
    return peaks.zipWithNext { a, b -> ((b - a) * 1000.0 / fs).toInt() }
}

/** جلسة شرائط جارية محفوظة للاستئناف بعد المغادرة/قتل العملية. */
internal data class PtbxlSavedSession(
    val level: Int?,
    val stripIds: List<String>,
    val optionCodes: List<List<String>>,
    val round: Int,
    val score: Int,
    val pickedCode: String?,
    val missedCodes: List<String>
) {
    fun encode(): String = listOf(
        level?.toString() ?: "",
        round.toString(),
        score.toString(),
        pickedCode ?: "",
        missedCodes.joinToString(","),
        stripIds.joinToString(","),
        optionCodes.joinToString("/") { it.joinToString(",") }
    ).joinToString(";")

    companion object {
        fun decode(raw: String?): PtbxlSavedSession? {
            val parts = raw?.split(";") ?: return null
            if (parts.size != 7) return null
            val stripIds = parts[5].split(",").filter { it.isNotBlank() }
            val optionCodes = parts[6].split("/")
                .map { group -> group.split(",").filter { it.isNotBlank() } }
            val round = parts[1].toIntOrNull() ?: return null
            val score = parts[2].toIntOrNull() ?: return null
            if (stripIds.isEmpty() || optionCodes.size != stripIds.size) return null
            if (round !in stripIds.indices) return null
            return PtbxlSavedSession(
                level = parts[0].toIntOrNull(),
                stripIds = stripIds,
                optionCodes = optionCodes,
                round = round,
                score = score,
                pickedCode = parts[3].ifBlank { null },
                missedCodes = parts[4].split(",").filter { it.isNotBlank() }
            )
        }
    }
}

/** عدد الشرائط المتاحة لمستوى (أو الكل) — رقم حقيقي من الحزمة. */
internal fun ptbxlAvailableCount(envelope: PtbxlEnvelope, level: Int?): Int =
    envelope.usableStrips().count { level == null || (it.level ?: 1) == level }

/** جلسات جاهزة حتمية: الشرائط مرتبة بالمستوى ثم المعرّف،
 * مقسمة جلسات من عشرة يختار الطالب أيّاً منها. */
internal fun ptbxlReadySessions(
    envelope: PtbxlEnvelope,
    sessionSize: Int = PTBXL_ROUNDS
): List<List<PtbxlStripDto>> {
    if (sessionSize <= 0) return emptyList()
    return envelope.usableStrips()
        .sortedWith(compareBy({ it.level ?: 1 }, { it.id ?: "" }))
        .chunked(sessionSize)
}

/** إعادة بناء سؤال محفوظ بخياراته نفسها عند الاستئناف. */
internal fun ptbxlQuestionFromCodes(
    envelope: PtbxlEnvelope,
    strip: PtbxlStripDto,
    optionCodes: List<String>
): PtbxlQuestion? {
    val correct = envelope.diagnosis(strip.code) ?: return null
    val options = optionCodes.mapNotNull { envelope.diagnosis(it) }
    if (options.none { it.code == correct.code } || options.size < 2) return null
    return PtbxlQuestion(strip = strip, correct = correct, options = options)
}

/** حجم حزمة الشرائط كما يُعرض على زر التحميل الصريح. */
internal fun ptbxlPackSizeText(bytes: Long?): String {
    if (bytes == null || bytes <= 0) return "الحجم غير متاح دون اتصال"
    val mb = bytes / 1_000_000.0
    return String.format(java.util.Locale.US, "%.1f MB", mb)
}
