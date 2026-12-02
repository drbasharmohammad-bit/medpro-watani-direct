package sy.medpro.watani.integration

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.explanation.ExplanationRepository
import java.io.File
import java.security.MessageDigest

/**
 * 1.2.70 O1, layer-3 style proof on the repository's real seams:
 * an explanation layer SEEDED ON DISK (index + one shard, in the
 * exact on-disk shapes the repository itself writes — legacy
 * plaintext, which the phase-2b store migrates on read) must be
 * served by fetchExplanation WITHOUT any network path deciding
 * the answer: this sandbox has no activation token, so the
 * gateway switch point (WorkerActivationApi.contentRequest)
 * yields null and the pre-O1 network-first order could only have
 * answered "no explanation". Cache-first answers the record.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExplanationCacheFirstIntegrationTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun shardFileName(shardName: String): String {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(shardName.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
        return "$hash.json"
    }

    @Test
    fun diskSeededLayerServesTheExplanationLocally() = runBlocking {
        val dir = File(context.filesDir, "explanation_layers").apply { mkdirs() }
        File(dir, "index.json").writeText(
            """
            {"files":{"shard_a.json":{"count":1}},
             "qid_index":{"NAT-TST-0001":"shard_a.json"}}
            """.trimIndent()
        )
        File(dir, shardFileName("shard_a.json")).writeText(
            """
            [{"id":"NAT-TST-0001",
              "explanation":{"summary":"زبدة تجريبية",
                             "why_correct":"لأنه الجواب الصح",
                             "why_wrong":{"ب":"لأنه خطأ"}},
              "confidence":"high"}]
            """.trimIndent()
        )

        val result = ExplanationRepository(context).fetchExplanation("NAT-TST-0001")

        assertTrue("local layer must succeed, got $result", result.isSuccess)
        val content = result.getOrNull()
        assertNotNull("the seeded record must be served", content)
        assertEquals("زبدة تجريبية", content!!.summary)
        assertEquals("لأنه الجواب الصح", content.whyCorrect)
    }

    @Test
    fun diskSeededLayerDecidesAbsenceLocallyToo() = runBlocking {
        val dir = File(context.filesDir, "explanation_layers").apply { mkdirs() }
        File(dir, "index.json").writeText(
            """
            {"files":{"shard_a.json":{"count":1}},
             "qid_index":{"NAT-TST-0001":"shard_a.json"}}
            """.trimIndent()
        )
        File(dir, shardFileName("shard_a.json")).writeText(
            """[{"id":"NAT-TST-0001","explanation":{"summary":"زبدة"}}]"""
        )

        // A question whose shard IS on disk but holds no record for
        // it: the local layer decides "no explanation" (success
        // null) instead of falling into an unbounded network wait.
        val result = ExplanationRepository(context).fetchExplanation("NAT-TST-9999")

        assertTrue(result.isSuccess)
        assertEquals(null, result.getOrNull())
    }
}
