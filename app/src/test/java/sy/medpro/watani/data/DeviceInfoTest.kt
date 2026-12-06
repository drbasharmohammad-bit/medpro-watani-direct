package sy.medpro.watani.data

import android.content.res.Configuration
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

    // 1.2.75 small-tablet fix (strict rule): tablet at >=600dp
    // smallest width, OR at >=560dp when Android reports a
    // LARGE/XLARGE screen. A phone must never pass as a tablet.

    @Test
    fun smallTabletUnder600_withLargeScreen_isTablet() {
        // Owner's small tablet: just under 600dp, but Android
        // classifies the screen as large.
        assertEquals(
            DeviceInfo.KIND_TABLET,
            DeviceInfo.kindForDevice(580, Configuration.SCREENLAYOUT_SIZE_LARGE)
        )
        assertEquals(
            DeviceInfo.KIND_TABLET,
            DeviceInfo.kindForDevice(560, Configuration.SCREENLAYOUT_SIZE_XLARGE)
        )
    }

    @Test
    fun tabletAt600dp_isTabletWhateverTheSizeClass() {
        assertEquals(
            DeviceInfo.KIND_TABLET,
            DeviceInfo.kindForDevice(600, Configuration.SCREENLAYOUT_SIZE_NORMAL)
        )
        assertEquals(
            DeviceInfo.KIND_TABLET,
            DeviceInfo.kindForDevice(720, Configuration.SCREENLAYOUT_SIZE_LARGE)
        )
    }

    @Test
    fun antiCheat_largePhone_isPhone() {
        // A large phone (~450dp, SIZE_NORMAL) satisfies neither branch.
        assertEquals(
            DeviceInfo.KIND_PHONE,
            DeviceInfo.kindForDevice(450, Configuration.SCREENLAYOUT_SIZE_NORMAL)
        )
        assertEquals(
            DeviceInfo.KIND_PHONE,
            DeviceInfo.kindForDevice(360, Configuration.SCREENLAYOUT_SIZE_NORMAL)
        )
        assertEquals(
            DeviceInfo.KIND_PHONE,
            DeviceInfo.kindForDevice(480, Configuration.SCREENLAYOUT_SIZE_NORMAL)
        )
    }

    @Test
    fun antiCheat_noSingleSignalAloneMakesATablet() {
        // SIZE_LARGE alone, below the 560dp floor: still a phone.
        assertEquals(
            DeviceInfo.KIND_PHONE,
            DeviceInfo.kindForDevice(450, Configuration.SCREENLAYOUT_SIZE_LARGE)
        )
        assertEquals(
            DeviceInfo.KIND_PHONE,
            DeviceInfo.kindForDevice(559, Configuration.SCREENLAYOUT_SIZE_LARGE)
        )
        // Just under 600dp without a large size class: still a phone.
        assertEquals(
            DeviceInfo.KIND_PHONE,
            DeviceInfo.kindForDevice(580, Configuration.SCREENLAYOUT_SIZE_NORMAL)
        )
        assertEquals(
            DeviceInfo.KIND_PHONE,
            DeviceInfo.kindForDevice(599, Configuration.SCREENLAYOUT_SIZE_NORMAL)
        )
    }
}
