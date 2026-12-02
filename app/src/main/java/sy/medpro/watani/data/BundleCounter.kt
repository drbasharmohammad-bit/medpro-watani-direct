package sy.medpro.watani.data

/**
 * Build 1.2.72 (downloads audit D1) — the «حزمة الإكمال» phase
 * that follows every bank-section download (explanation shards,
 * then UWorld figures) gets a published counter and a decided
 * end state.
 *
 * On 1.2.71 the phase ran with no counter at all — the section
 * card sat at «جارٍ التحميل» with a full bar while shards and
 * figures trickled in — and the FIRST failed shard or figure
 * aborted the whole bundle, so the end banner could not even
 * say how much was missing. These pure helpers carry the phase
 * text and the incomplete messages so the wording is pinned by
 * unit tests, exactly like the concepts helpers of the same
 * build.
 */

/** One section's live bundle counter, published in UiState. */
data class BundleCounter(
    val label: String,
    val done: Int,
    val total: Int
)

const val BUNDLE_LABEL_EXPLANATIONS = "الشروحات"
const val BUNDLE_LABEL_UWORLD_MEDIA = "الأشكال"

/** The section card's meta line during the bundle phase. */
fun bundlePhaseText(counter: BundleCounter): String =
    "جارٍ إكمال ${counter.label} ${counter.done}/${counter.total}"

/**
 * The explanations-incomplete banner text. With counts it names
 * exactly what remains (the retry fetches only the missing
 * shards — landed ones are cached); without counts it is the
 * legacy 1.2.70 text, unchanged.
 */
fun explanationsIncompleteMessage(remaining: Int, total: Int): String =
    if (remaining > 0 && total > 0) {
        "تم تحميل أسئلة القسم، لكن شروحاتها لم تكتمل (بقيت $remaining من $total) — اضغط «إعادة محاولة الشروحات» لإكمالها."
    } else {
        "تم تحميل أسئلة القسم، لكن شروحاتها لم تكتمل — اضغط «إعادة محاولة الشروحات» لإكمالها."
    }

/** The UWorld-figures counterpart of [explanationsIncompleteMessage]. */
fun uworldMediaIncompleteMessage(remaining: Int, total: Int): String =
    if (remaining > 0 && total > 0) {
        "تم تحميل أسئلة القسم، لكن أشكاله لم تكتمل (بقيت $remaining من $total) — اضغط «إعادة محاولة الأشكال» لإكمالها."
    } else {
        "تم تحميل أسئلة القسم، لكن أشكاله لم تكتمل — اضغط «إعادة محاولة الأشكال» لإكمالها."
    }
