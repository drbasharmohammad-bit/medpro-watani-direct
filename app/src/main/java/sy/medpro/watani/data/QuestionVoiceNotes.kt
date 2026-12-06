package sy.medpro.watani.data

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * «ملاحظة صوتية على سؤال» (1.2.74) — LOCAL-ONLY, for the
 * student himself.
 *
 * Owner's rules (14:37 + correction 15:06, 5 Dec 2026):
 * - MAX LENGTH = 2 MINUTES (120 seconds) — explicitly NOT 1 minute.
 *   The cap exists because of storage space, so the audio is kept
 *   small: AAC mono, 16 kHz, 32 kbps — a full 2-minute note is
 *   ~480 KB. The cap is enforced in THREE places: the recorder
 *   auto-stops at 120 s (MediaRecorder max-duration + an internal
 *   Handler backstop), the UI countdown stops it, and the local
 *   builder rejects anything over 120 s / 2 MB.
 * - The note lives ONLY on the student's device (app-private
 *   filesDir/voice_notes/ + a per-account list). It is the
 *   student's own study aid: he records it so HE remembers the
 *   information when he revises the question. NOTHING about a
 *   voice note ever leaves the device — no upload, no server
 *   row, no R2 file, no owner review (the owner explicitly does
 *   NOT want to review voice notes).
 * - Microphone permission (RECORD_AUDIO) is requested at runtime;
 *   a denial shows a clear message and never crashes.
 *
 * Flow: mic button → permission → record (live timer, 2:00 max)
 * → stop → review (play it back) → save on this device (or
 * re-record). On a question that already has a note the student
 * sees it, can play it, re-record it, or delete it.
 */

/** Hard cap: a voice note is at most 2 minutes. */
const val VOICE_NOTE_MAX_SECONDS: Int = 120

/** The recorder also enforces this in milliseconds. */
const val VOICE_NOTE_MAX_DURATION_MS: Long = VOICE_NOTE_MAX_SECONDS * 1000L

/** Local sanity guard (the recorder never produces files this
 * big at 32 kbps, but a corrupt/foreign file must never be
 * saved as a note). */
const val VOICE_NOTE_MAX_BYTES: Long = 2L * 1024L * 1024L

/** Recorder settings (voice-grade, small files): AAC in MP4,
 * mono, 16 kHz, 32 kbps → ~4 KB per second, ~480 KB for 2 min. */
private const val VOICE_NOTE_SAMPLE_RATE_HZ: Int = 16000
private const val VOICE_NOTE_BIT_RATE_BPS: Int = 32000

/** Timer math units (the VoiceNoteTimer conversions below). */
private const val MILLIS_PER_SECOND: Long = 1000L
private const val SECONDS_PER_MINUTE: Int = 60

/** Pure timer math (unit-testable off-device): whole seconds
 * elapsed, whole seconds remaining (never negative), whether the
 * cap is reached, and the "M:SS" label the UI shows. */
object VoiceNoteTimer {
    fun elapsedSeconds(elapsedMs: Long): Int = (elapsedMs / MILLIS_PER_SECOND).toInt().coerceAtLeast(0)

    fun remainingSeconds(elapsedMs: Long): Int =
        (VOICE_NOTE_MAX_SECONDS - elapsedSeconds(elapsedMs)).coerceAtLeast(0)

    fun isAtCap(elapsedMs: Long): Boolean = elapsedMs >= VOICE_NOTE_MAX_DURATION_MS

    fun format(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        return "${s / SECONDS_PER_MINUTE}:${(s % SECONDS_PER_MINUTE).toString().padStart(2, '0')}"
    }
}

/** A voice note saved LOCALLY on the student's device, tied to
 * one question (one note per question — re-recording replaces
 * the old one). The audio file lives in
 * filesDir/voice_notes/<fileName>; this row is its metadata.
 * NOTHING about a voice note ever leaves the device: no upload,
 * no server row, no owner review (owner decision 15:06, 5 Dec
 * 2026 — the note is for the student himself, so he remembers
 * the information when he revises). */
data class VoiceNote(
    val questionKey: String,
    val questionId: String,
    val sourcePath: String,
    val subject: String,
    val title: String,
    val fileName: String,
    val durationSeconds: Int,
    val sizeBytes: Long,
    val createdAt: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("questionKey", questionKey)
        put("questionId", questionId)
        put("sourcePath", sourcePath)
        put("subject", subject)
        put("title", title)
        put("fileName", fileName)
        put("durationSeconds", durationSeconds)
        put("sizeBytes", sizeBytes)
        put("createdAt", createdAt)
    }

    companion object {
        fun fromJson(obj: JSONObject): VoiceNote? {
            val questionKey = obj.optString("questionKey", "")
            val fileName = obj.optString("fileName", "")
            if (questionKey.isBlank() || fileName.isBlank()) return null
            return VoiceNote(
                questionKey = questionKey,
                questionId = obj.optString("questionId", ""),
                sourcePath = obj.optString("sourcePath", ""),
                subject = obj.optString("subject", ""),
                title = obj.optString("title", ""),
                fileName = fileName,
                durationSeconds = obj.optInt("durationSeconds", 0),
                sizeBytes = obj.optLong("sizeBytes", 0L),
                createdAt = obj.optLong("createdAt", 0L)
            )
        }
    }
}

/** Local voice notes: audio in filesDir/voice_notes/ + a
 * per-account SharedPreferences JSON list (one row per
 * question — the same per-account scoping as the reports
 * outbox, so a note belongs to the signed-in student). No
 * network is involved anywhere in this class: nothing here
 * is ever uploaded. */
// 1.2.74: the 11 functions ARE the store's API (dir, new file,
// get, save, delete, list, load...) - they belong together;
// splitting the store would scatter one local list across two
// classes.
@Suppress("TooManyFunctions")
class VoiceNoteStore(private val context: Context) {

    fun notesDir(): File = File(context.filesDir, NOTES_DIR).apply { if (!exists()) mkdirs() }

    fun newAudioFile(): File = File(notesDir(), "${UUID.randomUUID()}.m4a")

    fun audioFile(note: VoiceNote): File = File(notesDir(), note.fileName)

    /** The saved note for this question, or null. */
    fun get(questionKey: String): VoiceNote? =
        load().firstOrNull { it.questionKey == questionKey }

    fun hasNote(questionKey: String): Boolean = get(questionKey) != null

    /** All saved notes, newest first (the "my voice notes" list). */
    fun list(): List<VoiceNote> =
        load().sortedByDescending { it.createdAt }

    fun load(): List<VoiceNote> {
        val prefs = context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_NOTES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { VoiceNote.fromJson(it) } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Saves (or replaces) the note for its question. A
     * re-recording deletes the previous audio file, so a
     * question never keeps stale audio behind. */
    fun save(note: VoiceNote) {
        val current = load().toMutableList()
        val old = current.firstOrNull { it.questionKey == note.questionKey }
        if (old != null && old.fileName != note.fileName) {
            try {
                File(notesDir(), old.fileName).delete()
            } catch (_: Exception) {
            }
        }
        current.removeAll { it.questionKey == note.questionKey }
        current.add(note)
        saveAll(current)
    }

    /** Deletes the note for a question (row + audio file).
     * Returns true when a note existed. */
    fun delete(questionKey: String): Boolean {
        val current = load().toMutableList()
        val old = current.firstOrNull { it.questionKey == questionKey } ?: return false
        current.removeAll { it.questionKey == questionKey }
        saveAll(current)
        try {
            File(notesDir(), old.fileName).delete()
        } catch (_: Exception) {
        }
        return true
    }

    private fun saveAll(entries: List<VoiceNote>) {
        val arr = JSONArray()
        entries.forEach { arr.put(it.toJson()) }
        context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
            .edit().putString(KEY_NOTES, arr.toString()).apply()
    }

    private fun prefsName(): String {
        // Defensive: FirebaseAuth.getInstance() throws when no
        // FirebaseApp is initialised (e.g. unit tests) — a
        // local-only note must never crash on that.
        val uid = try {
            FirebaseAuth.getInstance().currentUser?.uid
        } catch (_: Exception) {
            null
        }
        return if (uid.isNullOrBlank()) "watani_voice_notes" else "watani_voice_notes_$uid"
    }

    companion object {
        const val NOTES_DIR: String = "voice_notes"
        private const val KEY_NOTES = "notes_json"
    }
}

/** Builds a local voice-note row for a finished recording.
 * Returns null when the recording is unusable (too short, too
 * long, or the file is missing/oversized) — the caller shows
 * the reason. The row is saved locally by [VoiceNoteStore.save];
 * it is never sent anywhere. */
// 1.2.74: the 7 params ARE the note (its 5 identity fields + the
// audio file + its duration); bundling them would hide the build
// contract for no gain.
@Suppress("LongParameterList")
fun buildVoiceNote(
    questionKey: String,
    questionId: String,
    sourcePath: String,
    subject: String,
    title: String,
    audioFile: File,
    durationSeconds: Int
): VoiceNote? {
    val key = questionKey.trim().take(QUESTION_REPORT_MAX_KEY_CHARS)
    val size = audioFile.length()
    val valid = durationSeconds in 1..VOICE_NOTE_MAX_SECONDS &&
        audioFile.exists() &&
        size > 0L &&
        size <= VOICE_NOTE_MAX_BYTES &&
        key.isNotBlank()
    return if (!valid) {
        null
    } else {
        VoiceNote(
            questionKey = key,
            questionId = questionId.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
            sourcePath = sourcePath.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
            subject = subject.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
            title = title.trim().take(QUESTION_REPORT_MAX_KEY_CHARS),
            fileName = audioFile.name,
            durationSeconds = durationSeconds,
            sizeBytes = size,
            createdAt = System.currentTimeMillis()
        )
    }
}

/**
 * Thin MediaRecorder wrapper. The 120-second cap is enforced by
 * the recorder itself ([MediaRecorder.setMaxDuration] fires
 * MEDIA_RECORDER_INFO_MAX_DURATION_REACHED and stops the
 * recording) AND by an internal Handler backstop, so the cap
 * holds even if the UI that shows the countdown is destroyed.
 * [elapsedMs] is the single clock the UI ticks from.
 *
 * Usage: start() → (UI ticks elapsedMs, stops at cap) → stop()
 * returns the finished file, or cancel() deletes it. Every
 * failure is a null/false return, never an exception to the UI.
 */
class VoiceNoteRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startElapsedRealtimeMs: Long = 0L
    private var stoppedAtCap = false
    // Frozen at the moment the recording stops (cap or manual):
    // after an auto-stop at the cap [recorder] is already null,
    // so without this the finished duration would read as 0 and
    // the UI would mistake a full 2-minute note for "too short".
    private var frozenElapsedMs: Long = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val capStopRunnable = Runnable {
        stoppedAtCap = true
        stopInternal()
    }

    val isRecording: Boolean get() = recorder != null

    /** Milliseconds since [start] while recording; the frozen
     * finished duration after a stop; 0 before any recording. */
    val elapsedMs: Long
        get() = if (recorder != null) SystemClock.elapsedRealtime() - startElapsedRealtimeMs else frozenElapsedMs

    val stoppedBecauseOfCap: Boolean get() = stoppedAtCap

    /** Starts recording into [outputFile]. False = could not start
     * (mic busy, no permission — the caller checks permission
     * first and shows the denial message). */
    fun start(outputFile: File): Boolean {
        if (recorder != null) return false
        return try {
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioChannels(1)
            rec.setAudioSamplingRate(VOICE_NOTE_SAMPLE_RATE_HZ)
            rec.setAudioEncodingBitRate(VOICE_NOTE_BIT_RATE_BPS)
            rec.setMaxDuration(VOICE_NOTE_MAX_DURATION_MS.toInt())
            rec.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    stoppedAtCap = true
                    stopInternal()
                }
            }
            rec.setOutputFile(outputFile.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            this.outputFile = outputFile
            stoppedAtCap = false
            frozenElapsedMs = 0L
            startElapsedRealtimeMs = SystemClock.elapsedRealtime()
            mainHandler.postDelayed(capStopRunnable, VOICE_NOTE_MAX_DURATION_MS)
            true
        } catch (_: Exception) {
            try {
                recorder?.release()
            } catch (_: Exception) {
            }
            recorder = null
            // NB: qualified — the parameter `outputFile` shadows the
            // property of the same name in this scope.
            this.outputFile = null
            false
        }
    }

    /**
     * Stops and returns the finished file, or null when nothing
     * usable was recorded (stopped too fast, or the recorder
     * died). A stop after the cap still returns the file — the
     * recording itself was already capped at 120 s.
     */
    fun stop(): File? {
        val file = outputFile
        outputFile = null
        stopInternal()
        if (file == null || !file.exists() || file.length() <= 0L) {
            file?.delete()
            return null
        }
        return file
    }

    /** Discards the recording and deletes the file. */
    fun cancel() {
        val file = outputFile
        outputFile = null
        stopInternal()
        file?.delete()
    }

    private fun stopInternal() {
        mainHandler.removeCallbacks(capStopRunnable)
        val rec = recorder
        if (rec != null) {
            // Freeze the finished duration BEFORE the recorder
            // goes null — the UI reads it after an auto-stop.
            frozenElapsedMs = SystemClock.elapsedRealtime() - startElapsedRealtimeMs
        }
        recorder = null
        // NB: outputFile is NOT cleared here on purpose. An
        // auto-stop at the cap runs this first; stop() must still
        // be able to return the finished file afterwards, so only
        // stop() / cancel() (the consumers) clear it.
        if (rec == null) return
        try {
            rec.stop()
        } catch (_: Exception) {
            // Stopped with no audio captured (too fast, or the
            // mic died): the file is unusable; stop() / cancel()
            // delete it above.
        }
        try {
            rec.release()
        } catch (_: Exception) {
        }
    }
}

/** Minimal local playback of a recorded file (review before
 * sending). The UI owns the lifecycle: call [release] when the
 * dialog closes. */
class VoiceNotePlayer {
    private var player: MediaPlayer? = null
    private var onDone: (() -> Unit)? = null

    val isPlaying: Boolean get() = try {
        player?.isPlaying == true
    } catch (_: Exception) {
        false
    }

    fun play(file: File, onCompletion: () -> Unit): Boolean {
        stop()
        return try {
            val mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener {
                onDone = null
                try {
                    mp.release()
                } catch (_: Exception) {
                }
                player = null
                onCompletion()
            }
            mp.setOnErrorListener { _, _, _ ->
                onDone = null
                try {
                    mp.release()
                } catch (_: Exception) {
                }
                player = null
                onCompletion()
                true
            }
            onDone = onCompletion
            mp.prepare()
            mp.start()
            player = mp
            true
        } catch (_: Exception) {
            onDone = null
            player = null
            false
        }
    }

    fun stop() {
        val mp = player
        player = null
        onDone = null
        if (mp == null) return
        try {
            if (mp.isPlaying) mp.stop()
        } catch (_: Exception) {
        }
        try {
            mp.release()
        } catch (_: Exception) {
        }
    }

    fun release() = stop()
}
