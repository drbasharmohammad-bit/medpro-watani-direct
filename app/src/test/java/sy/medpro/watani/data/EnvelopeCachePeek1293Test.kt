package sy.medpro.watani.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 1.2.93 flicker fix: peek seeds first frames from the process
 * parse cache without stamp validation; get() still validates. */
class EnvelopeCachePeek1293Test {

    @Test
    fun peekReturnsCachedValueAndGetStillValidatesStamp() {
        val cache = EnvelopeCache<String>()
        assertNull(cache.peek("cases_de.json"))
        cache.put("cases_de.json", "stamp-1", 10, "parsed")
        assertEquals("parsed", cache.peek("cases_de.json"))
        assertEquals("parsed", cache.get("cases_de.json", "stamp-1"))
        // A stamp mismatch drops the stale entry for both paths.
        assertNull(cache.get("cases_de.json", "stamp-2"))
        assertNull(cache.peek("cases_de.json"))
    }
}
