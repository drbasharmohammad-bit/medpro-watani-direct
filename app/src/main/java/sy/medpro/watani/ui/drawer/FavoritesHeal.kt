package sy.medpro.watani.ui.drawer

import android.content.Context
import sy.medpro.watani.data.WataniRepository

/**
 * 1.2.119 legacy favorites heal: heart keys saved before
 * payloads existed resolve against the offline question
 * index (downloaded sections) so old favorites open too.
 * Split from AllDrawerScreens.kt for the file function cap.
 */

/** Resolves legacy heart keys against the offline question
 * index (downloaded sections) and stores each payload. Returns
 * true when the store may have changed. Failure is silent: the
 * legacy row stays readable with a delete action. */
@Suppress("TooGenericExceptionCaught")
internal suspend fun healLegacyFavorites(
    context: Context,
    payloadStore: sy.medpro.watani.data.SavedQuestionsStore,
    legacy: List<String>
): Boolean {
    return try {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val repo = WataniRepository(context)
            val index = sy.medpro.watani.data.QuestionSearchIndex(context)
            try {
                sy.medpro.watani.data.ensureQuestionSearchIndex(repo, index)
                legacy.forEach { key ->
                    index.findByQidOrText(key)?.let { doc ->
                        payloadStore.save(legacyPayload(key, doc))
                    }
                }
            } finally {
                index.close()
            }
        }
        true
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}

internal fun legacyPayload(
    key: String,
    doc: sy.medpro.watani.data.SearchDoc
): sy.medpro.watani.data.SavedQuestion {
    return sy.medpro.watani.data.SavedQuestion(
        key = key,
        questionId = doc.qid,
        sourcePath = doc.sectionPath,
        subject = doc.subject,
        title = doc.topic.ifBlank { doc.subject },
        stem = doc.text,
        options = doc.options,
        correctIndices = if (doc.correctIndex >= 0) {
            listOf(doc.correctIndex)
        } else {
            emptyList()
        },
        explanation = doc.explanation,
        whyCorrect = null,
        whyWrong = null,
        summary = null,
        zubda = null,
        ltr = false,
        savedAt = System.currentTimeMillis()
    )
}

/** A legacy favorite with no resolvable payload: show its stem
 * when the key is the stem itself, otherwise a plain label —
 * never the raw question id. */
internal fun legacyFavoriteLabel(item: String): String {
    val looksLikeStem = item.contains(' ') && item.length > LEGACY_STEM_MIN_CHARS
    return if (looksLikeStem) {
        item
    } else {
        sy.medpro.watani.data.tr(
            "عنصر محفوظ سابقاً — أعد إضافته من بطاقته ليفتح من هنا"
        )
    }
}

private const val LEGACY_STEM_MIN_CHARS = 24
