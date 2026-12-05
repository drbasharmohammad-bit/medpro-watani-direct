package sy.medpro.watani.data

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * «ملاحظة صوتية على سؤال» (1.2.74) — LOCAL-ONLY (owner correction
 * 15:06, 5 Dec 2026): the note is the student's own study aid and
 * NEVER leaves the device. Layer-2 pins for the pure core: the
 * 2-minute cap (120 s, NOT 60), the timer math (elapsed /
 * remaining / "M:SS" label), the note validation (too short, too
 * long, missing or oversized file are all rejected before saving),
 * and the local store (one note per question, re-record replaces
 * the old audio, delete removes row + file, list newest first).
 * There is deliberately NO upload / sync / gateway test here:
 * a voice note must never be sent to the server.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuestionVoiceNotesLogicTest {

    // ---------------- the cap ----------------

    @Test
    fun capIsTwoMinutesNotOne() {
        assertEquals(120, VOICE_NOTE_MAX_SECONDS)
        assertEquals(120_000L, VOICE_NOTE_MAX_DURATION_MS)
    }

    @Test
    fun timerMath() {
        assertEquals(0, VoiceNoteTimer.elapsedSeconds(0L))
        assertEquals(37, VoiceNoteTimer.elapsedSeconds(37_400L))
        assertEquals(120, VoiceNoteTimer.elapsedSeconds(120_000L))
        assertEquals(120, VoiceNoteTimer.remainingSeconds(0L))
        assertEquals(83, VoiceNoteTimer.remainingSeconds(37_000L))
        assertEquals(0, VoiceNoteTimer.remainingSeconds(120_000L))
        assertEquals(0, VoiceNoteTimer.remainingSeconds(999_000L))
        assertFalse(VoiceNoteTimer.isAtCap(119_999L))
        assertTrue(VoiceNoteTimer.isAtCap(120_000L))
        assertTrue(VoiceNoteTimer.isAtCap(200_000L))
    }

    @Test
    fun timerFormat() {
        assertEquals("0:00", VoiceNoteTimer.format(0))
        assertEquals("0:05", VoiceNoteTimer.format(5))
        assertEquals("1:07", VoiceNoteTimer.format(67))
        assertEquals("2:00", VoiceNoteTimer.format(120))
        assertEquals("0:00", VoiceNoteTimer.format(-3))
    }

    // ---------------- note validation ----------------

    private fun writeAudioFile(bytes: Int): File {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dir = File(context.cacheDir, "voice_note_test").apply { mkdirs() }
        return File(dir, "test-${System.nanoTime()}.m4a").apply { writeBytes(ByteArray(bytes) { 1 }) }
    }

    private fun buildNote(file: File, seconds: Int, key: String = "NAT-JRA-0291"): VoiceNote? {
        return buildVoiceNote(
            questionKey = key,
            questionId = key,
            sourcePath = "questions/الجراحة العامة.json",
            subject = "الجراحة العامة",
            title = "الجراحة العامة",
            audioFile = file,
            durationSeconds = seconds
        )
    }

    @Test
    fun validNoteBuilds() {
        val file = writeAudioFile(4096)
        val note = buildNote(file, 45)
        assertNotNull(note)
        assertEquals(45, note!!.durationSeconds)
        assertEquals(4096L, note.sizeBytes)
        assertEquals("NAT-JRA-0291", note.questionKey)
        assertFalse(note.fileName.isBlank())
        assertTrue(note.createdAt > 0L)
    }

    @Test
    fun tooShortTooLongOrMissingAreRejected() {
        val file = writeAudioFile(4096)
        assertNull(buildNote(file, 0))
        assertNull(buildNote(file, 121))
        assertNull(buildNote(File("/no/such/file.m4a"), 30))
        val empty = writeAudioFile(0)
        assertNull(buildNote(empty, 30))
    }

    @Test
    fun oversizedFileIsRejected() {
        val big = writeAudioFile((VOICE_NOTE_MAX_BYTES + 1).toInt())
        assertNull(buildNote(big, 120))
    }

    @Test
    fun blankQuestionKeyIsRejected() {
        val file = writeAudioFile(1024)
        assertNull(
            buildVoiceNote(
                questionKey = "   ",
                questionId = "",
                sourcePath = "",
                subject = "",
                title = "",
                audioFile = file,
                durationSeconds = 10
            )
        )
    }

    @Test
    fun noteJsonRoundTrip() {
        val file = writeAudioFile(2048)
        val note = buildNote(file, 90)!!
        val restored = VoiceNote.fromJson(note.toJson())
        assertNotNull(restored)
        assertEquals(note.questionKey, restored!!.questionKey)
        assertEquals(90, restored.durationSeconds)
        assertEquals(2048L, restored.sizeBytes)
        assertEquals(note.fileName, restored.fileName)
        assertNull(VoiceNote.fromJson(org.json.JSONObject().apply { put("questionKey", "") }))
    }

    // ---------------- local store (one note per question) ----------------

    private fun freshStore(): VoiceNoteStore {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // A clean slate per test: drop the JSON list and the dir.
        context.getSharedPreferences("watani_voice_notes", Context.MODE_PRIVATE).edit().clear().apply()
        val store = VoiceNoteStore(context)
        store.notesDir().deleteRecursively()
        return store
    }

    private fun recordedNote(store: VoiceNoteStore, key: String, seconds: Int, bytes: Int = 2048): VoiceNote {
        val file = store.newAudioFile().apply { writeBytes(ByteArray(bytes) { 7 }) }
        return buildVoiceNote(
            questionKey = key,
            questionId = key,
            sourcePath = "questions/x.json",
            subject = "موضوع",
            title = "عنوان",
            audioFile = file,
            durationSeconds = seconds
        )!!
    }

    @Test
    fun storeSaveAndGet() {
        val store = freshStore()
        assertFalse(store.hasNote("K1"))
        assertNull(store.get("K1"))
        val note = recordedNote(store, "K1", 45)
        store.save(note)
        assertTrue(store.hasNote("K1"))
        val back = store.get("K1")
        assertNotNull(back)
        assertEquals(45, back!!.durationSeconds)
        assertEquals(note.fileName, back.fileName)
        assertTrue(store.audioFile(back).exists())
    }

    @Test
    fun reRecordReplacesOldNoteAndDeletesOldAudio() {
        val store = freshStore()
        val first = recordedNote(store, "K1", 30)
        store.save(first)
        val oldFile = store.audioFile(first)
        assertTrue(oldFile.exists())
        val second = recordedNote(store, "K1", 60)
        store.save(second)
        assertEquals(1, store.load().size)
        assertEquals(60, store.get("K1")!!.durationSeconds)
        assertFalse("old audio must be deleted on re-record", oldFile.exists())
        assertTrue(store.audioFile(second).exists())
    }

    @Test
    fun deleteRemovesRowAndFile() {
        val store = freshStore()
        val note = recordedNote(store, "K1", 20)
        store.save(note)
        val file = store.audioFile(note)
        assertTrue(store.delete("K1"))
        assertFalse(store.hasNote("K1"))
        assertFalse(file.exists())
        assertTrue(store.load().isEmpty())
        assertFalse("second delete reports nothing to delete", store.delete("K1"))
    }

    @Test
    fun listIsNewestFirst() {
        val store = freshStore()
        val a = recordedNote(store, "KA", 10)
        Thread.sleep(5)
        val b = recordedNote(store, "KB", 20)
        store.save(a)
        store.save(b)
        val listed = store.list()
        assertEquals(listOf("KB", "KA"), listed.map { it.questionKey })
    }

    @Test
    fun corruptStoreJsonReadsAsEmpty() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("watani_voice_notes", Context.MODE_PRIVATE)
            .edit().putString("notes_json", "{not json").apply()
        assertTrue(VoiceNoteStore(context).load().isEmpty())
    }

    @Test
    fun newAudioFileIsM4aUnderNotesDir() {
        val store = freshStore()
        val file = store.newAudioFile()
        assertTrue(file.name.endsWith(".m4a"))
        assertEquals("voice_notes", file.parentFile?.name)
    }
}
