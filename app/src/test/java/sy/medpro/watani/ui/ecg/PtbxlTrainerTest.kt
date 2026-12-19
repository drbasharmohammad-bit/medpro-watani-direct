package sy.medpro.watani.ui.ecg

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.data.PtbxlDiagnosisDto
import sy.medpro.watani.data.PtbxlEnvelope
import sy.medpro.watani.data.PtbxlSampleCodec
import sy.medpro.watani.data.PtbxlStripDto
import kotlin.random.Random

/**
 * PTB-XL trainer contract: the sample codec must decode exactly
 * what scripts/build_ecg_ptbxl_pack.py encodes (vectors below are
 * the builder's own output), sessions are graded and repeat-free,
 * distractors prefer the correct diagnosis's category, and the
 * post-answer R-peak markers land on real peaks.
 */
class PtbxlTrainerTest {

    @Test
    fun codecDecodesBuilderVectors() {
        assertEquals(listOf(0), PtbxlSampleCodec.decodeLead("AA=="))
        assertEquals(
            listOf(0, 100, -50, 1000, -1000, 12345),
            PtbxlSampleCodec.decodeLead("AMgBqwK0EJ8fwtAB")
        )
        assertEquals(
            listOf(-119, -55, 64, 86, -91),
            PtbxlSampleCodec.decodeLead("7QGAAe4BLOEC")
        )
        assertEquals(
            (-500..499 step 37).toList(),
            PtbxlSampleCodec.decodeLead(
                "5wdKSkpKSkpKSkpKSkpKSkpKSkpKSkpKSkpKSko="
            )
        )
    }

    @Test
    fun codecRejectsMalformedInput() {
        assertEquals(emptyList<Int>(), PtbxlSampleCodec.decodeLead(""))
        assertEquals(emptyList<Int>(), PtbxlSampleCodec.decodeLead("!!!"))
        // Truncated varint (continuation bit with no terminator).
        assertEquals(emptyList<Int>(), PtbxlSampleCodec.decodeLead("gA=="))
    }

    private fun diagnosis(code: String, category: String, level: Int) =
        PtbxlDiagnosisDto(code, "ar-$code", code, level, category, listOf("II"), "شرح")

    private fun strip(id: String, code: String, level: Int) = PtbxlStripDto(
        id = id, ecgId = 1, code = code, level = level, age = 50,
        sex = "M", hr = 70, samplesB64 = mapOf("II" to "AA==")
    )

    private fun envelope(): PtbxlEnvelope {
        val diagnoses = listOf(
            diagnosis("NORM", "الأساسيات", 1),
            diagnosis("AFIB", "النظم", 1),
            diagnosis("SBRAD", "النظم", 1),
            diagnosis("STACH", "النظم", 1),
            diagnosis("CLBBB", "التوصيل", 2),
            diagnosis("CRBBB", "التوصيل", 2),
            diagnosis("WPW", "التوصيل", 3)
        )
        val strips = diagnoses.flatMap { diag ->
            (1..6).map { n -> strip("s-${diag.code}-$n", diag.code!!, diag.level!!) }
        }
        return PtbxlEnvelope(
            version = 1, count = strips.size, fs = 100,
            leads = listOf("II"), source = "PTB-XL", license = "CC BY 4.0",
            attribution = "PTB-XL CC BY 4.0",
            diagnoses = diagnoses, strips = strips
        )
    }

    @Test
    fun sessionIsRepeatFreeAndClimbsLevels() {
        val session = ptbxlSessionStrips(envelope(), level = null, random = Random(7))
        assertEquals(PTBXL_ROUNDS, session.size)
        assertEquals(session.size, session.map { it.id }.distinct().size)
        val levels = session.map { it.level ?: 0 }
        assertEquals(levels.sorted(), levels)
    }

    @Test
    fun sessionRespectsLevelFilter() {
        val session = ptbxlSessionStrips(envelope(), level = 1, random = Random(7))
        assertEquals(PTBXL_ROUNDS, session.size)
        assertTrue(session.all { it.level == 1 })
        assertEquals(listOf(1, 2, 3), ptbxlLevels(envelope()))
    }

    @Test
    fun questionOptionsContainCorrectAndSameCategoryFirst() {
        val env = envelope()
        val question = ptbxlQuestion(
            env, strip("s-AFIB-1", "AFIB", 1), random = Random(3)
        )!!
        assertEquals("AFIB", question.correct.code)
        assertEquals(PTBXL_OPTION_COUNT, question.options.size)
        assertEquals(
            question.options.size,
            question.options.map { it.code }.distinct().size
        )
        // AFIB has two same-category peers (SBRAD, STACH): both are
        // always among the three distractors.
        val codes = question.options.map { it.code }.toSet()
        assertTrue("SBRAD" in codes && "STACH" in codes)
    }

    @Test
    fun rPeaksLandOnSyntheticBeats() {
        val samples = MutableList(1000) { 0 }
        for (peak in listOf(100, 200, 305, 400, 520)) {
            samples[peak - 1] = 400
            samples[peak] = 1000
            samples[peak + 1] = 300
        }
        assertEquals(
            listOf(100, 200, 305, 400, 520),
            ptbxlRPeaks(samples, fs = 100)
        )
        assertEquals(
            listOf(1000, 1050, 950, 1200),
            ptbxlRrMs(listOf(100, 200, 305, 400, 520), fs = 100)
        )
        assertEquals(emptyList<Int>(), ptbxlRPeaks(List(1000) { 0 }, fs = 100))
    }

    @Test
    fun markerLeadFallsBackWhenLeadTwoIsFlat() {
        val beats = MutableList(1000) { 0 }
        for (peak in listOf(100, 200, 300, 400)) beats[peak] = 1000
        val (lead, peaks) = ptbxlMarkerLead(
            mapOf("II" to List(1000) { 0 }, "V5" to beats, "I" to beats),
            fs = 100
        )
        assertEquals("V5", lead)
        assertEquals(listOf(100, 200, 300, 400), peaks)
    }

    @Test
    fun envelopeContractParses() {
        val json = """
            {"version":1,"count":1,"fs":100,"leads":["I","II"],
             "source":"PTB-XL","license":"CC BY 4.0",
             "attribution":"PTB-XL CC BY 4.0",
             "diagnoses":[{"code":"NORM","ar":"طبيعي","en":"Normal ECG",
               "level":1,"category":"الأساسيات","focusLeads":["II"],
               "explainAr":"شرح"}],
             "strips":[{"id":"ptbxl-00001","ecgId":1,"code":"NORM",
               "level":1,"age":56,"sex":"F","hr":70,
               "samplesB64":{"II":"AMgBqwK0EJ8fwtAB"}}]}
        """.trimIndent()
        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val env = moshi.adapter(PtbxlEnvelope::class.java).fromJson(json)!!
        assertEquals(1, env.usableStrips().size)
        assertEquals("CC BY 4.0", env.license)
        val strip = env.strips!!.first().toEcgStrip(env.sampleRate())!!
        assertEquals(listOf(0, 100, -50, 1000, -1000, 12345), strip.leadSamples("II"))
        assertEquals("II", strip.rhythmLead())
    }

    @Test
    fun largerPackAlwaysWinsOverBundled312() {
        // 1.2.89: المدمجة 312 لا ترجع فوق المنزّلة 1000 أبداً.
        fun envOf(n: Int) = PtbxlEnvelope(
            version = 2, count = n, fs = 100, leads = null,
            source = null, license = null, attribution = null,
            diagnoses = listOf(diagnosis("NORM", "الأساسيات", 1)),
            strips = (1..n).map { strip("s$it", "NORM", 1) }
        )
        val bundled = envOf(312)
        val full = envOf(1000)
        assertEquals(1000, ptbxlPreferLarger(bundled, full)!!.usableStrips().size)
        assertEquals(1000, ptbxlPreferLarger(full, bundled)!!.usableStrips().size)
        assertEquals(312, ptbxlPreferLarger(bundled, null)!!.usableStrips().size)
        assertEquals(1000, ptbxlPreferLarger(null, full)!!.usableStrips().size)
    }
}
