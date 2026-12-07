package sy.medpro.watani.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.io.IOException

/**
 * Lightweight session-count-index family of [WataniPackRepository], moved
 * verbatim out of the class (1.2.77 TooManyFunctions cure, CI run
 * 47720864793) as same-package extension functions — every call
 * site keeps its receiver shape, and [WataniRepository] still
 * delegates through [WataniPackRepository.sessionCountsIndexEntry].
 * The index itself is unchanged: built from the same parse as the
 * envelope, stamped with the registry hash of the bytes it was
 * parsed from, so a re-download invalidates it exactly as before.
 *
 * Catch handling (docs/CATCH_CONVENTION.md §1.1): these are a
 * read-only cache lookup and a best-effort persist — a corrupt or
 * unreadable entry falls back to the full envelope, and a failed
 * persist only means the next list build falls back. Both paths
 * catch only the specific failures Moshi/prefs can raise
 * ([IOException] for parse/encode, [ClassCastException] for a
 * prefs value stored under another type) and log them with
 * [Log.w]; nothing is swallowed silently.
 */

private fun WataniPackRepository.sessionCountsPrefs(): SharedPreferences =
    context.getSharedPreferences(WataniRepository.SESSION_COUNTS_PREFS, Context.MODE_PRIVATE)

/** The persisted light session-count index for the shard at
 * [path] — subject name + per-session question counts, in shard
 * order — or null when no entry was built from the bytes the
 * downloaded-sections registry currently holds for the path
 * (never downloaded, hash moved on, or the entry is unreadable).
 * Cheap and synchronous: two prefs reads, no file I/O, no parse
 * of the shard body. */
fun WataniPackRepository.sessionCountsIndexEntry(path: String): SessionCountsIndexEntry? {
    val registryHash = host.downloadedSectionsState.value
        .firstOrNull { it.sectionPath == path }?.hash
    return try {
        val raw = registryHash?.let { sessionCountsPrefs().getString(path, null) }
        if (raw == null || raw.substringBefore('\n') != registryHash) {
            null
        } else {
            moshi.adapter(SessionCountsIndexEntry::class.java)
                .fromJson(raw.substringAfter('\n'))
        }
    } catch (e: IOException) {
        // Moshi parse failure (JsonDataException is an IOException):
        // corrupt entry, fall back to the full envelope. Logged.
        Log.w("WataniSessionCountsIndex", "session-count index unreadable for $path", e)
        null
    } catch (e: ClassCastException) {
        // A prefs value stored under this key with another type:
        // same fallback as a corrupt entry, logged.
        Log.w("WataniSessionCountsIndex", "session-count index unreadable for $path", e)
        null
    }
}

/** Builds/persists the session-count index for a freshly parsed
 * subject [envelope], stamped with the registry [registryHash]
 * of the bytes it was parsed from. Best-effort: a failure here
 * only means the next list build falls back to the envelope. */
internal fun WataniPackRepository.persistSessionCountsIndex(
    path: String,
    registryHash: String,
    envelope: SubjectEnvelope
) {
    try {
        val entry = SessionCountsIndexEntry(
            subjectName = envelope.subjectName,
            counts = SectionIndex.sessionCounts(envelope)
        )
        val json = moshi.adapter(SessionCountsIndexEntry::class.java).toJson(entry)
        sessionCountsPrefs().edit().putString(path, "$registryHash\n$json").apply()
    } catch (e: IOException) {
        // Moshi encode failure: the index simply is not persisted
        // and the next list build falls back to the envelope. Logged.
        Log.w("WataniSessionCountsIndex", "could not persist session-count index for $path", e)
    }
}
