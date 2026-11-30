package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 1.2.62 device item: the phone/tablet kind rule behind the gateway's
 * one-phone + one-tablet slots (doctor's policy, 30 Nov 2026). The
 * boundary is the standard Android smallest-width rule: ≥600dp = tablet.
 */
class DeviceInfoTest {

    @Test
    fun phoneWidths_arePhone() {
        assertEquals(DeviceInfo.KIND_PHONE, DeviceInfo.kindForSmallestWidthDp(320))
        assertEquals(DeviceInfo.KIND_PHONE, DeviceInfo.kindForSmallestWidthDp(360))
        assertEquals(DeviceInfo.KIND_PHONE, DeviceInfo.kindForSmallestWidthDp(411))
        assertEquals(DeviceInfo.KIND_PHONE, DeviceInfo.kindForSmallestWidthDp(599))
    }

    @Test
    fun tabletWidths_areTablet() {
        assertEquals(DeviceInfo.KIND_TABLET, DeviceInfo.kindForSmallestWidthDp(600))
        assertEquals(DeviceInfo.KIND_TABLET, DeviceInfo.kindForSmallestWidthDp(720))
        assertEquals(DeviceInfo.KIND_TABLET, DeviceInfo.kindForSmallestWidthDp(800))
    }
}
