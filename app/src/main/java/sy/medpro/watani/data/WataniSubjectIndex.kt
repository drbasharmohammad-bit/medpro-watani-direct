package sy.medpro.watani.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.io.IOException

/**
 * Lightweight topic-index family of [WataniPackRepository], moved
 * verbatim out of the class (1.2.77 TooManyFunctions cure, CI run
 * 47718306762) as same-package extension functions — every call
 * site keeps its receiver shape, and [WataniRepository] still
 * delegates through [WataniPackRepository.subjectIndexEntry].
 * The index itself is unchanged: built from the same parse as the
 * envelope, stamped with the registry hash of the bytes it was
 * parsed from, so a re-download invalidates it exactly as before.
 */

private fun WataniPackRepository.subjectIndexPrefs(): SharedPreferences =
    context.getSharedPreferences(WataniRepository.SUBJECT_INDEX_PREFS, Context.MODE_PRIVATE)

/** The persisted lightweight topic index for the shard at
 * [path] — topic names + question counts + session names/years
 * + counts, no question text — or null when no entry was built
 * from the bytes the downloaded-sections registry currently
 * holds for the path (never parsed, hash moved on after a
 * re-download, or the entry is unreadable). Cheap and
 * synchronous: two prefs reads, no file I/O, no parse of the
 * shard body — the topic screen renders from this instantly. */
fun WataniPackRepository.subjectIndexEntry(path: String): SubjectIndexEntry? {
    val registryHash = host.downloadedSectionsState.value
        .firstOrNull { it.sectionPath == path }?.hash
    return try {
        val raw = registryHash?.let { subjectIndexPrefs().getString(path, null) }
        if (raw == null || raw.substringBefore('\n') != registryHash) {
            null
        } else {
            moshi.adapter(SubjectIndexEntry::class.java)
                .fromJson(raw.substringAfter('\n'))
        }
    } catch (e: IOException) {
        // Catch convention (docs/CATCH_CONVENTION.md §1.1): read-only
        // index lookup — a corrupt/unreadable entry falls back to the
        // full envelope (callers render that state); logged so a
        // corrupt entry is visible, never silently masked. Moshi
        // parse failures surface as IOException (JsonDataException).
        Log.w("WataniSubjectIndex", "subject index unreadable for $path", e)
        null
    } catch (e: ClassCastException) {
        // A prefs value stored under this key with another type:
        // same fallback as a corrupt entry, logged.
        Log.w("WataniSubjectIndex", "subject index unreadable for $path", e)
        null
    }
}

/** Builds/persists the lightweight topic index for a freshly
 * parsed subject [envelope], stamped with the registry
 * [registryHash] of the bytes it was parsed from (same
 * invalidation as the session-count index). Best-effort: a
 * failure here only means the next topic entry falls back to
 * the full envelope. */
internal fun WataniPackRepository.persistSubjectIndex(
    path: String,
    registryHash: String,
    envelope: SubjectEnvelope
) {
    try {
        val entry = SubjectIndexEntry(
            subjectName = envelope.subjectName,
            topics = envelope.topics.orEmpty().map {
                SubjectIndexTopic(
                    name = it.name,
                    count = it.questions?.size ?: 0
                )
            },
            sessions = envelope.sessions.orEmpty().map {
                SubjectIndexSession(
                    id = it.id,
                    name = it.name,
                    year = it.year,
                    count = it.questions?.size ?: it.questionCount ?: 0
                )
            }
        )
        persistSubjectIndexEntry(path, registryHash, entry)
    } catch (e: IOException) {
        // Best-effort persist: a failure only means the next topic
        // entry falls back to the full envelope; logged, never silent.
        Log.w("WataniSubjectIndex", "could not persist subject index for $path", e)
    }
}

/** Persists a prebuilt index (built during staging's streaming
 * verification) stamped with the installed bytes' hash. */
internal fun WataniPackRepository.persistSubjectIndexEntry(
    path: String,
    registryHash: String,
    entry: SubjectIndexEntry
) {
    try {
        val json = moshi.adapter(SubjectIndexEntry::class.java).toJson(entry)
        subjectIndexPrefs().edit().putString(path, "$registryHash\n$json").apply()
    } catch (e: IOException) {
        Log.w("WataniSubjectIndex", "could not persist subject index for $path", e)
    }
}
