package sy.medpro.watani.data

/**
 * Phase-3 hardening (Nov 2026) — pure HLS playlist rewriting for the
 * encrypted-at-rest library trees (design §4.2). No Android APIs here:
 * every function is a plain String transform so it is unit-testable on
 * the JVM (see HlsPlaylistRewriteTest).
 *
 * Playback session shape:
 *  - The master playlist is decrypted in memory only, its variant
 *    references are rewritten to the BARE FILE NAMES of the decrypted
 *    variant temp files (master + variants all land in cacheDir, so a
 *    relative bare name resolves next to the master temp).
 *  - Each variant playlist is decrypted in memory only, its segment
 *    references are rewritten to the custom scheme
 *    `watani-enc:///<itemId>/<segmentFileName>`, which
 *    [EncryptedHlsDataSource] resolves against the item's encrypted
 *    tree on disk and decrypts in memory while streaming.
 *  - Tag lines, blank lines and ordering are preserved verbatim. A URI
 *    carried inside a tag attribute (EXT-X-KEY / EXT-X-MAP `URI="..."`)
 *    is rewritten by the same rules. Our library trees carry no key/map
 *    tags today; the handling exists so a future tree cannot silently
 *    leak a plaintext segment reference past the rewriter.
 *
 *  - OFFLINE-PLAYBACK FIX (Dec 2026): the session master MUST use
 *    [rewriteMasterForSession], not [rewriteMaster]. The bare names
 *    [rewriteMaster] produces do NOT match the variant temps' real
 *    names on disk (`restricted_tmp_hls_<itemId>_<variant>`), so a
 *    bare reference resolves to a cache file that does not exist and
 *    ExoPlayer's variant-playlist load fails — downloaded videos
 *    never play. The session form references the variants through
 *    `watani-enc:///` instead, served straight from the encrypted
 *    tree, so no temp file name has to match anything.
 */
object HlsPlaylistRewrite {

    /** Custom scheme served by [EncryptedHlsDataSource]. */
    const val ENC_SCHEME_PREFIX = "watani-enc:///"

    /** File-name portion of a playlist/segment reference or URL. */
    fun fileNameOf(ref: String): String =
        ref.trim().substringBefore('?').substringAfterLast('/')
            .takeIf { it.isNotBlank() } ?: "file"

    private fun rewriteTagUri(line: String, rewrite: (String) -> String): String {
        val marker = "URI=\""
        val start = line.indexOf(marker)
        val valueStart = start + marker.length
        val valueEnd = if (start < 0) -1 else line.indexOf('"', valueStart)
        return if (start < 0 || valueEnd < 0) {
            line
        } else {
            val uri = line.substring(valueStart, valueEnd)
            line.substring(0, valueStart) + rewrite(uri) + line.substring(valueEnd)
        }
    }

    private fun rewrite(
        playlistText: String,
        refRewrite: (String) -> String
    ): String {
        return playlistText.lines().joinToString("\n") { rawLine ->
            val line = rawLine.trim()
            when {
                line.isEmpty() -> rawLine
                line.startsWith("#") -> rewriteTagUri(line, refRewrite)
                else -> refRewrite(line)
            }
        }
    }

    /** Master playlist: variant references become bare temp file names.
     * Kept for its existing contract/tests. A playback session must
     * NOT use this: see [rewriteMasterForSession]. */
    fun rewriteMaster(playlistText: String): String =
        rewrite(playlistText) { ref -> fileNameOf(ref) }

    /**
     * Master playlist for a playback SESSION (offline): variant
     * references become `watani-enc:///<itemId>/<variantFileName>`
     * URIs, served by [EncryptedHlsDataSource] straight from the
     * item's encrypted tree on disk.
     *
     * The bare names [rewriteMaster] produces do not match the
     * session variant temps' real names in cacheDir (they carry a
     * `restricted_tmp_hls_<itemId>_` prefix), so a bare reference
     * resolves against the master temp to a file that does not
     * exist and the player's variant-playlist load fails with
     * file-not-found — a downloaded multi-variant video never
     * plays, with or without a connection. Serving the variants
     * through `watani-enc` removes the temp-name coupling
     * entirely: the master temp is the only session file the
     * player opens by path, and every other playlist/segment
     * comes from the encrypted tree with no network involved.
     */
    fun rewriteMasterForSession(playlistText: String, itemId: String): String =
        rewrite(playlistText) { ref -> ENC_SCHEME_PREFIX + itemId + "/" + fileNameOf(ref) }

    /** Variant playlist: segment references become `watani-enc:///` URIs. */
    fun rewriteVariant(playlistText: String, itemId: String): String =
        rewrite(playlistText) { ref -> ENC_SCHEME_PREFIX + itemId + "/" + fileNameOf(ref) }

    /** Plain segment/variant references of a playlist, in order
     * (tag lines and blanks excluded). Used by the downloader to walk
     * the tree and by the session builder to find variant playlists. */
    fun mediaReferences(playlistText: String): List<String> =
        playlistText.lines().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
}
