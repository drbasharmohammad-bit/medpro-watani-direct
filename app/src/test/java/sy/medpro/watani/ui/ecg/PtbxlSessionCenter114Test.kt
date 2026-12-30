package sy.medpro.watani.ui.ecg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sy.medpro.watani.data.PtbxlDiagnosisDto
import sy.medpro.watani.data.PtbxlEnvelope
import sy.medpro.watani.data.PtbxlStripDto

class PtbxlSessionCenter114Test {
    private fun envelope(): PtbxlEnvelope {
        val diagnoses = (1..4).map { n ->
            PtbxlDiagnosisDto("D$n", "تشخيص $n", "D$n", n.coerceAtMost(3), "فئة", listOf("II"), "شرح")
        }
        val strips = (1..25).map { n ->
            PtbxlStripDto(
                id = "s$n", ecgId = n, code = "D${(n % 4) + 1}",
                level = (n % 3) + 1, age = 40 + n, sex = if (n % 2 == 0) "F" else "M",
                hr = 70, samplesB64 = mapOf("II" to "AA==")
            )
        }
        return PtbxlEnvelope(1, strips.size, 100, listOf("II"), "PTB-XL", "CC BY 4.0", "PTB-XL", diagnoses, strips)
    }

    @Test fun readySessionsCoverAllStripsOnce() {
        val sessions = ptbxlReadySessions(envelope())
        assertEquals(listOf(10, 10, 5), sessions.map { it.size })
        assertEquals(25, sessions.flatten().map { it.id }.distinct().size)
    }

    @Test fun availableCountByLevel() {
        val env = envelope()
        assertEquals(25, ptbxlAvailableCount(env, null))
        assertEquals(
            env.usableStrips().count { it.level == 1 },
            ptbxlAvailableCount(env, 1)
        )
    }

    @Test fun savedSessionRoundTrip() {
        val saved = PtbxlSavedSession(
            level = 2,
            stripIds = listOf("s1", "s2"),
            optionCodes = listOf(listOf("D1", "D2"), listOf("D3", "D4")),
            round = 1,
            score = 1,
            pickedCode = "D3",
            missedCodes = listOf("D2")
        )
        assertEquals(saved, PtbxlSavedSession.decode(saved.encode()))
        assertNull(PtbxlSavedSession.decode("broken"))
        assertNull(PtbxlSavedSession.decode(null))
    }

    @Test fun questionFromSavedCodes() {
        val env = envelope()
        val strip = env.usableStrips().first()
        val question = ptbxlQuestionFromCodes(
            env, strip, listOf(strip.code!!, "D1", "D2")
        )!!
        assertEquals(strip.code, question.correct.code)
        assertTrue(question.options.any { it.code == strip.code })
    }

    @Test fun packSizeTextReal() {
        assertEquals("17.9 MB", ptbxlPackSizeText(17_901_375))
        assertEquals("الحجم غير متاح دون اتصال", ptbxlPackSizeText(null))
    }
}
