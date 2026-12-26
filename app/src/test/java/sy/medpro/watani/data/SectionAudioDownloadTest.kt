package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Owner rule 2026-12-13 — section audio is one resumable
 * download: completed bundles/packs are never re-fetched,
 * an interrupted file resumes (206) or restarts alone when
 * the server ignores Range (200, the live behaviour), and
 * progress is honest bytes.
 */
class SectionAudioDownloadTest {

    private val german = (1..9).map {
        SectionAudioFile("tools/cases_de_audio/bundle-0$it.mp3", "sha$it", 19_000_000L)
    }

    @Test
    fun firstEntryPlansWholeSection() {
        assertEquals(9, sectionRemainingFiles(german, emptySet()).size)
        assertEquals(171_000_000L, sectionTotalBytes(german))
    }

    @Test
    fun interruptionNeverRestartsFromZero() {
        val done = german.take(4).map { it.serverPath }.toSet()
        val remaining = sectionRemainingFiles(german, done)
        assertEquals(5, remaining.size)
        assertEquals("tools/cases_de_audio/bundle-05.mp3", remaining.first().serverPath)
    }

    @Test
    fun resumeHonours206AndRestartsOnlyOn200() {
        assertEquals(ResumeAction.APPEND, resumeAction(5_000_000L, 206))
        // Live server ignores Range: whole file again, this
        // file only — the rest of the section stays on disk.
        assertEquals(ResumeAction.RESTART, resumeAction(5_000_000L, 200))
        assertEquals(ResumeAction.RESTART, resumeAction(0L, 200))
        assertEquals(ResumeAction.FAIL, resumeAction(5_000_000L, 500))
        assertEquals(ResumeAction.FAIL, resumeAction(5_000_000L, 416))
    }

    @Test
    fun progressIsClampedHonestBytes() {
        assertEquals(0f, sectionProgressFraction(0L, 171_000_000L))
        assertEquals(0.5f, sectionProgressFraction(85_500_000L, 171_000_000L))
        // كل البايتات نزلت لكن الاكتمال لم يتأكد بعد: 99٪ لا 100.
        assertEquals(0.99f, sectionProgressFraction(171_000_000L, 171_000_000L))
        assertEquals(0.99f, sectionProgressFraction(200_000_000L, 171_000_000L))
        assertEquals(0f, sectionProgressFraction(10L, 0L))
    }
}
