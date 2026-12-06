package sy.medpro.watani.ui.library

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.data.WordBox

/**
 * Reader backup codec (1.2.75, P1-1): the pure JSON round-trip of
 * the per-device backup document — highlights (with their colour
 * and note), quick bookmarks, named bookmarks and the saved page,
 * per book. The codec is deliberately tolerant: a malformed book
 * is skipped, a wholly malformed document returns null instead of
 * throwing, so a corrupt cloud copy can never wipe local data.
 *
 * Runs under Robolectric (the repository-suite pattern): the codec is
 * org.json, which is an Android-framework stub on the plain JVM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReaderBackupCodecTest {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    private fun rect(text: String) =
        WordBox(text = text, x0 = 0.25f, y0 = 0.1f, x1 = 0.5f, y1 = 0.15f)

    private fun doc() = ReaderBackupCodec.BackupDoc(
        version = ReaderBackupCodec.VERSION,
        updatedAt = 1_700_000_000_000L,
        books = listOf(
            ReaderBackupCodec.BackupBook(
                key = "book_a_123",
                name = "كتاب أ",
                fileLength = 4_096L,
                highlights = listOf(
                    TextHighlightDto(
                        page = 4,
                        rects = listOf(rect("قصور"), rect("القلب")),
                        text = "قصور القلب",
                        color = "blue",
                        note = "سؤال امتحان متكرر"
                    ),
                    TextHighlightDto(
                        page = 1,
                        rects = listOf(rect("تعريف")),
                        text = "تعريف",
                        color = null,
                        note = null
                    )
                ),
                bookmarks = listOf(2, 5),
                namedBookmarks = listOf(
                    NamedBookmarkDto(page = 4, title = "القلب", color = "blue", folder = "قلبية"),
                    NamedBookmarkDto(page = 0, title = "البداية")
                ),
                lastPage = 4,
                totalPages = 120
            )
        )
    )

    @Test
    fun roundTripPreservesEverything() {
        val original = doc()
        val restored = ReaderBackupCodec.fromJson(ReaderBackupCodec.toJson(original))
        assertEquals(original, restored)
    }

    @Test
    fun roundTripPreservesColourAndNote() {
        val restored = ReaderBackupCodec.fromJson(ReaderBackupCodec.toJson(doc()))!!
        val coloured = restored.books.single().highlights.single { it.page == 4 }
        assertEquals("blue", coloured.color)
        assertEquals("سؤال امتحان متكرر", coloured.note)
        // The same DTOs also survive the Moshi adapter the reader
        // persists with (the @JsonClass generated adapter path).
        val adapter = moshi.adapter<List<TextHighlightDto>>(
            Types.newParameterizedType(List::class.java, TextHighlightDto::class.java)
        )
        val viaMoshi = adapter.fromJson(adapter.toJson(restored.books.single().highlights))
        assertEquals(restored.books.single().highlights, viaMoshi)
    }

    @Test
    fun malformedDocumentReturnsNull() {
        assertNull(ReaderBackupCodec.fromJson("not json at all"))
        assertNull(ReaderBackupCodec.fromJson("{}"))
        assertNull(ReaderBackupCodec.fromJson(""))
    }

    @Test
    fun malformedBookIsSkippedNotFatal() {
        val json = ReaderBackupCodec.toJson(doc())
        val root = org.json.JSONObject(json)
        val books = root.getJSONArray("books")
        // A book without a key is malformed: it must be skipped
        // while the good book survives.
        books.put(org.json.JSONObject().put("name", "بلا مفتاح"))
        val restored = ReaderBackupCodec.fromJson(root.toString())
        assertEquals(1, restored?.books?.size)
        assertEquals("book_a_123", restored?.books?.single()?.key)
    }

    @Test
    fun emptyDocumentRoundTrips() {
        val empty = ReaderBackupCodec.BackupDoc(
            version = ReaderBackupCodec.VERSION, updatedAt = 0L, books = emptyList()
        )
        assertEquals(empty, ReaderBackupCodec.fromJson(ReaderBackupCodec.toJson(empty)))
    }
}
