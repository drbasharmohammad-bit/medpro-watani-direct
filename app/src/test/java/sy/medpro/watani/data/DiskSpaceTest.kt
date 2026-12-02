package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * 1.2.70 M8 — free-space decision + regenerable-folder LRU caps.
 * Red before the fix: DiskSpace did not exist (no StatFs check
 * anywhere in the app, no folder cap at all).
 */
class DiskSpaceTest {

    @Test
    fun hasRoomRequiresNeededPlusReserve() {
        val mb = 1024L * 1024
        assertTrue(DiskSpace.hasRoomFor(usableBytes = 200 * mb, neededBytes = 100 * mb))
        assertFalse(DiskSpace.hasRoomFor(usableBytes = 120 * mb, neededBytes = 100 * mb))
        // Unknown size still requires the reserve alone.
        assertTrue(DiskSpace.hasRoomFor(usableBytes = 60 * mb, neededBytes = 0L))
        assertFalse(DiskSpace.hasRoomFor(usableBytes = 40 * mb, neededBytes = 0L))
    }

    @Test
    fun pruneToCapEvictsOldestFirst() {
        val dir = Files.createTempDirectory("m8-prune").toFile()
        try {
            val old = File(dir, "old.bin").apply { writeBytes(ByteArray(600)) }
            old.setLastModified(1_000L)
            val fresh = File(dir, "new.bin").apply { writeBytes(ByteArray(600)) }
            fresh.setLastModified(9_000L)
            val deleted = DiskSpace.pruneToCap(dir, capBytes = 700L)
            assertEquals(1, deleted)
            assertFalse(old.exists())
            assertTrue(fresh.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun formatBytesIsStable() {
        assertEquals("300 B", DiskSpace.formatBytes(300L))
        assertEquals("2.0 MB", DiskSpace.formatBytes(2L * 1024 * 1024))
    }
}
