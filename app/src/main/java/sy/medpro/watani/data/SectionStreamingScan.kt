@file:Suppress("CyclomaticComplexMethod") // 1.2.106 download system
package sy.medpro.watani.data

import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonReader.Token
import java.io.File
import okio.buffer
import okio.source

// Crash fix 1.2.75 (Bug 3 — OutOfMemoryError in
// `WataniRepository.stageSectionDownload`, 16,777,232-byte
// allocation): the streaming JSON scanner behind
// [SectionStreamingVerify.verifySectionCountFile]. The old count
// check did `tempFile.readText()` — the WHOLE section JSON (16+
// MB) as one String — just to count its questions. This scanner
// walks the file with Moshi's [JsonReader] in one forward pass
// and records only COUNTS (array sizes, nested sums, declared
// counts); no element is ever materialized, no String is ever
// built from the file, and peak memory is one reader buffer.

internal const val STREAM_COUNT_FIELD = "count"
internal const val STREAM_TOTAL_FIELD = "total"
internal const val STREAM_QUESTIONS_FIELD = "questions"
internal const val STREAM_CASES_FIELD = "cases"
internal const val STREAM_GROUPS_FIELD = "groups"
internal const val STREAM_CLIPS_FIELD = "clips"
internal const val STREAM_STATIONS_FIELD = "stations"
internal const val STREAM_PATTERNS_FIELD = "patterns"
internal const val STREAM_STRIPS_FIELD = "strips"
internal const val STREAM_UNITS_FIELD = "units"
internal const val STREAM_ROUNDS_FIELD = "rounds"
internal const val STREAM_FILES_FIELD = "files"
internal const val STREAM_RECORDS_FIELD = "records"
internal const val STREAM_LINKS_FIELD = "links"
internal const val STREAM_TESTS_FIELD = "tests"
internal const val STREAM_QUIZ_FIELD = "quiz"
internal const val STREAM_TOPICS_FIELD = "topics"
internal const val STREAM_SESSIONS_FIELD = "sessions"
internal const val STREAM_SUBJECTS_FIELD = "subjects"
internal const val STREAM_SECTIONS_FIELD = "sections"
internal const val STREAM_YEARS_FIELD = "years"
internal const val STREAM_BOOKS_FIELD = "books"

/** The six count maps one streaming pass over a section
 * file fills (1.2.75 detekt cure): the maps used to be six
 * separate [SectionScan] constructor parameters, which put
 * the constructor over detekt's LongParameterList cap; they
 * now travel as one holder. A holder instance is never
 * shared between scans — each [SectionScan] owns fresh
 * empty maps. */
internal class SectionScanMaps(
    val arraySizes: MutableMap<String, Int> = mutableMapOf(),
    val nestedArraySums: MutableMap<String, Int> = mutableMapOf(),
    val nestedIntSums: MutableMap<String, Int> = mutableMapOf(),
    val mapEntryCounts: MutableMap<String, Int> = mutableMapOf(),
    val mapArraySums: MutableMap<String, Int> = mutableMapOf(),
    val mapIntSums: MutableMap<String, Int> = mutableMapOf()
)

/** The counts one streaming pass over a section file collects.
 * Body properties, not constructor parameters: the only
 * construction site is the no-arg `SectionScan()` in
 * [scanSectionFile], and a 7-parameter constructor still trips
 * detekt's LongParameterList (threshold 7, flagged at 7). */
internal class SectionScan {
    var topIsObject: Boolean = false
    var topIsArray: Boolean = false
    var topArrayCount: Int = 0
    var topArrayAllObjects: Boolean = true
    var declaredCount: Int? = null
    var declaredTotal: Int? = null
    var subjectName: String? = null
    val indexTopics: MutableList<SubjectIndexTopic> = mutableListOf()
    val indexSessions: MutableList<SubjectIndexSession> = mutableListOf()
    val maps: SectionScanMaps = SectionScanMaps()

    // Delegating views of [maps], so the existing readers keep
    // their `scan.arraySizes` / `scan.mapIntSums` … spellings
    // (and the KDoc links below keep resolving) — every view
    // is the holder's own map, never a copy.
    val arraySizes: MutableMap<String, Int> get() = maps.arraySizes
    val nestedArraySums: MutableMap<String, Int> get() = maps.nestedArraySums
    val nestedIntSums: MutableMap<String, Int> get() = maps.nestedIntSums
    val mapEntryCounts: MutableMap<String, Int> get() = maps.mapEntryCounts
    val mapArraySums: MutableMap<String, Int> get() = maps.mapArraySums
    val mapIntSums: MutableMap<String, Int> get() = maps.mapIntSums
}

/**
 * One forward streaming pass over [file]; returns only the
 * counts [SectionStreamingVerify] checks. Throws on malformed
 * JSON (the caller converts it to the user-facing failure).
 */
internal fun scanSectionFile(file: File): SectionScan {
    val scan = SectionScan()
    JsonReader.of(file.source().buffer()).use { reader ->
        when (reader.peek()) {
            Token.BEGIN_OBJECT -> scanTopObject(reader, scan)
            Token.BEGIN_ARRAY -> scanTopArray(reader, scan)
            Token.END_DOCUMENT -> Unit
            else -> reader.skipValue()
        }
    }
    return scan
}

/** The top-level object branch of [scanSectionFile]. */
private fun scanTopObject(reader: JsonReader, scan: SectionScan) {
    scan.topIsObject = true
    reader.beginObject()
    while (reader.hasNext()) {
        when (val name = reader.nextName()) {
            STREAM_COUNT_FIELD -> readDeclaredCount(reader, scan, false)
            STREAM_TOTAL_FIELD -> readDeclaredCount(reader, scan, true)
            "subject_name" -> if (reader.peek() == Token.STRING) {
                scan.subjectName = reader.nextString()
            } else {
                reader.skipValue()
            }
            else -> when (reader.peek()) {
                Token.BEGIN_ARRAY -> scanArrayField(reader, name, scan)
                Token.BEGIN_OBJECT -> scanObjectField(reader, name, scan)
                else -> reader.skipValue()
            }
        }
    }
    reader.endObject()
}

/** The top-level array branch of [scanSectionFile] (the bare-array
 * families: procedures, dosing drills, dawra sessions, explanation
 * shards). Only the element count and the all-objects flag are kept. */
private fun scanTopArray(reader: JsonReader, scan: SectionScan) {
    scan.topIsArray = true
    reader.beginArray()
    while (reader.hasNext()) {
        if (reader.peek() != Token.BEGIN_OBJECT) scan.topArrayAllObjects = false
        reader.skipValue()
        scan.topArrayCount += 1
    }
    reader.endArray()
}

/** Reads a top-level `count` (or Step 1 index `total`) field: a
 * number is kept, anything else (null included) is skipped and
 * leaves the declared count absent. */
private fun readDeclaredCount(reader: JsonReader, scan: SectionScan, isTotal: Boolean) {
    if (reader.peek() == Token.NUMBER) {
        val value = reader.nextInt()
        if (isTotal) scan.declaredTotal = value else scan.declaredCount = value
    } else {
        reader.skipValue()
    }
}

/** A top-level array field: its element count goes to
 * [SectionScan.arraySizes], and for object elements the nested
 * `questions` arrays and `count` ints are summed (the years /
 * subject / banks shapes count questions INSIDE their groups). */
private fun scanArrayField(reader: JsonReader, field: String, scan: SectionScan) {
    var size = 0
    reader.beginArray()
    while (reader.hasNext()) {
        if (reader.peek() == Token.BEGIN_OBJECT) {
            scanArrayElementObject(reader, field, scan)
        } else {
            reader.skipValue()
        }
        size += 1
    }
    reader.endArray()
    scan.arraySizes[field] = size
}

/** One object element of an array field: sums its nested
 * `questions` array (if any) and its `count` int (if any). */
private fun scanArrayElementObject(reader: JsonReader, field: String, scan: SectionScan) {
    var elName: String? = null
    var elId: String? = null
    var elYear: Any? = null
    var elQuestions = 0
    var elDeclared = 0
    reader.beginObject()
    while (reader.hasNext()) {
        when (val name = reader.nextName()) {
            "name" -> if (reader.peek() == Token.STRING) elName = reader.nextString() else reader.skipValue()
            "id" -> when (reader.peek()) {
                Token.STRING -> elId = reader.nextString()
                Token.NUMBER -> elId = reader.nextLong().toString()
                else -> reader.skipValue()
            }
            "year" -> when (reader.peek()) {
                Token.NUMBER -> elYear = reader.nextInt()
                Token.STRING -> elYear = reader.nextString()
                else -> reader.skipValue()
            }
            "questionCount" -> if (reader.peek() == Token.NUMBER) {
                elDeclared = reader.nextInt()
            } else {
                reader.skipValue()
            }
            STREAM_QUESTIONS_FIELD -> if (reader.peek() == Token.BEGIN_ARRAY) {
                val key = "$field.$STREAM_QUESTIONS_FIELD"
                val sum = scan.nestedArraySums[key] ?: 0
                elQuestions = countArrayElements(reader)
                scan.nestedArraySums[key] = sum + elQuestions
            } else {
                reader.skipValue()
            }
            STREAM_BOOKS_FIELD -> if (reader.peek() == Token.BEGIN_ARRAY) {
                // «ادرس مع MEDBOSS» index: books nested per series.
                val key = "$field.$STREAM_BOOKS_FIELD"
                val sum = scan.nestedArraySums[key] ?: 0
                scan.nestedArraySums[key] = sum + countArrayElements(reader)
            } else {
                reader.skipValue()
            }
            STREAM_COUNT_FIELD -> if (reader.peek() == Token.NUMBER) {
                val key = "$field.$STREAM_COUNT_FIELD"
                val sum = scan.nestedIntSums[key] ?: 0
                scan.nestedIntSums[key] = sum + reader.nextInt()
            } else {
                reader.skipValue()
            }
            else -> reader.skipValue()
        }
    }
    reader.endObject()
    when (field) {
        STREAM_TOPICS_FIELD -> scan.indexTopics += SubjectIndexTopic(elName, elQuestions)
        STREAM_SESSIONS_FIELD -> scan.indexSessions += SubjectIndexSession(
            elId, elName, elYear, if (elQuestions > 0) elQuestions else elDeclared
        )
    }
}

/** A top-level object (map) field: its entry count goes to
 * [SectionScan.mapEntryCounts] (the UWorld `records` maps), array
 * values are summed (the Step 1/2 links maps), and object values
 * contribute their `count` int (the explanations index `files`
 * map). */
private fun scanObjectField(reader: JsonReader, field: String, scan: SectionScan) {
    var entries = 0
    reader.beginObject()
    while (reader.hasNext()) {
        reader.nextName()
        when (reader.peek()) {
            Token.BEGIN_ARRAY -> {
                val sum = scan.mapArraySums[field] ?: 0
                scan.mapArraySums[field] = sum + countArrayElements(reader)
            }
            Token.BEGIN_OBJECT -> scanMapValueObject(reader, field, scan)
            else -> reader.skipValue()
        }
        entries += 1
    }
    reader.endObject()
    scan.mapEntryCounts[field] = entries
}

/** One object value of a map field: sums its `count` int (if any)
 * into [SectionScan.mapIntSums]. */
private fun scanMapValueObject(reader: JsonReader, field: String, scan: SectionScan) {
    reader.beginObject()
    while (reader.hasNext()) {
        if (reader.nextName() == STREAM_COUNT_FIELD && reader.peek() == Token.NUMBER) {
            val sum = scan.mapIntSums[field] ?: 0
            scan.mapIntSums[field] = sum + reader.nextInt()
        } else {
            reader.skipValue()
        }
    }
    reader.endObject()
}

/** Counts the elements of the array the reader is positioned at,
 * skipping each element without materializing it. */
private fun countArrayElements(reader: JsonReader): Int {
    var size = 0
    reader.beginArray()
    while (reader.hasNext()) {
        reader.skipValue()
        size += 1
    }
    reader.endArray()
    return size
}
