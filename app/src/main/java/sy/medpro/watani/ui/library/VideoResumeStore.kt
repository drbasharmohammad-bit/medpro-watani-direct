package sy.medpro.watani.ui.library

import android.content.Context
import android.net.Uri
import java.security.MessageDigest

/**
 * Durable watch position of a video (1.2.75 universal resume):
 * the player used to keep its position in `rememberSaveable`
 * only, which survived a process death but NOT leaving the
 * video and coming back later — a lecture restarted from zero
 * every time. The position (milliseconds) is now written to
 * disk on every 2-second snapshot, alongside the saveable
 * state, and read back when the video opens.
 *
 * The prefs key is a SHA-256 of the video URI, never the URI
 * itself: streamed gateway URLs carry an activation token, and
 * a token must never land in a prefs key (or any log). Only
 * the position is stored; a finished video clears its record
 * so the next play starts from the beginning.
 */
object VideoResumeStore {

    private const val PREFS_NAME = "video_resume_positions"

    fun position(context: Context, videoUri: Uri?): Long {
        if (videoUri == null) return 0L
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(keyFor(videoUri), 0L)
            .coerceAtLeast(0L)
    }

    fun recordPosition(context: Context, videoUri: Uri?, positionMs: Long) {
        if (videoUri == null || positionMs <= 0L) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putLong(keyFor(videoUri), positionMs).apply()
    }

    fun clearPosition(context: Context, videoUri: Uri?) {
        if (videoUri == null) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(keyFor(videoUri)).apply()
    }

    private fun keyFor(videoUri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(videoUri.toString().toByteArray(Charsets.UTF_8))
        return "pos_" + digest.joinToString("") { "%02x".format(it) }
    }
}
