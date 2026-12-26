package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DownloadSystem106Test {
    private fun entry(count: Int, hash: String, size: Long) =
        ManifestFileEntry(hash = hash, size = size, count = count, version = "v")

    private fun downloaded(path: String, count: Int, hash: String) =
        DownloadedSectionEntity(path, "v", hash, count, 1L)

    @Test
    fun groupPlanWataniChangedOnly() {
        val files = mapOf(
            "questions/القلبية.json" to entry(100, "a", 1000),
            "questions/الأذنية.json" to entry(120, "b2", 2000),
            "questions/الجلدية.json" to entry(80, "c", 500),
            "uworld/القلبية.json" to entry(10, "u", 100)
        )
        val onDevice = listOf(
            downloaded("questions/القلبية.json", 100, "a"),
            downloaded("questions/الأذنية.json", 120, "b1")
        )
        val plan = planGroupDownloads(files, onDevice, "watani") { true }
        assertEquals(listOf("questions/الجلدية.json"), plan.missing)
        assertEquals(listOf("questions/الأذنية.json"), plan.stale)
        assertEquals(1, plan.alreadyCurrent)
        assertEquals(2500L, plan.totalBytes)
        assertTrue(plan.hasUpdates)
    }

    @Test
    fun groupPlanUniversityIncludesTwinAndYearsOnly() {
        val files = mapOf(
            "dawrat_jami3at/damascus/أذنية.json" to entry(200, "a", 1000),
            "dawrat_jami3at/damascus_years/أذنية.json" to entry(200, "a2", 300),
            "dawrat_jami3at/damascus_years/عينية.json" to entry(50, "y", 400),
            "dawrat_jami3at/aleppo/قلبية.json" to entry(90, "z", 900)
        )
        val plan = planGroupDownloads(files, emptyList(), "uni:damascus") { true }
        assertEquals(
            listOf(
                "dawrat_jami3at/damascus/أذنية.json",
                "dawrat_jami3at/damascus_years/عينية.json"
            ),
            plan.toDownload
        )
        assertEquals(1700L, plan.totalBytes)
    }

    @Test
    fun retryAfterHonouredAndCapped() {
        assertEquals(5000L, parseRetryAfterMs("5"))
        val error = httpDownloadException(429, "30", "busy")
        assertEquals(30_000L, SectionDownloadRetryPolicy.retryWaitMs(1, error))
        val long = httpDownloadException(429, "3600", "busy")
        assertNull(SectionDownloadRetryPolicy.retryWaitMs(1, long))
        assertEquals(6, SectionDownloadRetryPolicy.MAX_RETRIES)
    }

    @Test
    fun syntheticResumeIdentity() {
        val entry = entry(100, "abc", 1234)
        val meta = AppUpdate.PartMeta(
            "questions/القلبية.json", sectionResumeIdentity(entry)!!, 1234
        )
        assertTrue(isSectionResumeSafe(meta, entry))
        assertFalse(isSectionResumeSafe(meta, entry(100, "xyz", 1234)))
        assertTrue(isSyntheticResumeIdentity(meta.etag))
    }

    @Test
    fun streamingVerifyBuildsSubjectIndex() {
        val file = File.createTempFile("subject", ".json")
        try {
            file.writeText(
                """
                {"subject_name":"القلبية","count":3,
                 "topics":[{"name":"قصور القلب","questions":[{},{}]},
                           {"name":"الذبحة","questions":[{}]}],
                 "sessions":[{"id":"s1","name":"2026","year":2026,"questions":[{},{},{}]}]}
                """.trimIndent()
            )
            val (count, index) = SectionStreamingVerify.verifySectionFile(
                "questions/القلبية.json", file
            )
            assertEquals(3, count)
            assertEquals("القلبية", index?.subjectName)
            assertEquals(2, index?.topics?.size)
            assertEquals(2, index?.topics?.get(0)?.count)
            assertEquals(1, index?.sessions?.size)
            assertEquals(3, index?.sessions?.get(0)?.count)
        } finally {
            file.delete()
        }
    }
}
