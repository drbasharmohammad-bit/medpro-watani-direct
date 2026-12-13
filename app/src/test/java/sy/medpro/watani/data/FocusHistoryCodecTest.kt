package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Owner order 2026-12-13: a focus session must be saved honestly —
 * what was studied (subject/section) and how long — and restored
 * exactly. Save/restore round-trip through the persisted JSON.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FocusHistoryCodecTest {

    @Test
    fun saveRestoreRoundTripKeepsSubjectSectionAndMinutes() {
        val records = listOf(
            FocusSessionRecord(
                endedAtMs = 1_700_000_000_000L,
                subject = "القلبية",
                section = "قصور القلب",
                minutes = 25,
                plannedMinutes = 25,
                completed = true
            ),
            FocusSessionRecord(
                endedAtMs = 1_699_000_000_000L,
                subject = "الهضمية والكبد",
                section = null,
                minutes = 12,
                plannedMinutes = 50,
                completed = false
            )
        )
        val restored = FocusHistoryCodec.decode(FocusHistoryCodec.encode(records))
        assertEquals(records, restored)
    }

    @Test
    fun prependKeepsNewestFirstAndCaps() {
        var records = emptyList<FocusSessionRecord>()
        repeat(FocusHistoryCodec.MAX_RECORDS + 5) { i ->
            records = FocusHistoryCodec.prepend(
                records,
                FocusSessionRecord(i.toLong(), "القلبية", null, 25, 25, true)
            )
        }
        assertEquals(FocusHistoryCodec.MAX_RECORDS, records.size)
        assertEquals(
            (FocusHistoryCodec.MAX_RECORDS + 4).toLong(),
            records.first().endedAtMs
        )
    }

    @Test
    fun corruptOrEmptyHistoryRestoresEmpty() {
        assertTrue(FocusHistoryCodec.decode(null).isEmpty())
        assertTrue(FocusHistoryCodec.decode("").isEmpty())
        assertTrue(FocusHistoryCodec.decode("not json").isEmpty())
    }
}
