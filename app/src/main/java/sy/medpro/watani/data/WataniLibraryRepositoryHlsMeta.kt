package sy.medpro.watani.data

import java.io.File

/** HLS meta file read/write and the encrypted-tree validity
 * check of [WataniLibraryRepository], moved verbatim out of the
 * class (D16-B, D16-A TooManyFunctions cure pattern) as
 * same-package extension functions — every call site keeps its
 * receiver shape. [hlsMetaFile] stays private: both of its
 * callers live in this file. */
private fun WataniLibraryRepository.hlsMetaFile(dir: File): File = File(dir, "hls_meta.json")

/** Reads `hls_meta.json`: file name -> plaintext size. Null when the
 * meta file is missing or unparseable (tree treated as absent). */

internal fun WataniLibraryRepository.readHlsMeta(dir: File): Map<String, Long>? {
    val meta = hlsMetaFile(dir)
    if (!meta.exists()) return null
    return try {
        val filesJson = org.json.JSONObject(meta.readText(Charsets.UTF_8))
            .getJSONObject("files")
        val out = mutableMapOf<String, Long>()
        val keys = filesJson.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = filesJson.getLong(k)
        }
        out
    } catch (_: Exception) {
        null
    }
}

internal fun WataniLibraryRepository.writeHlsMeta(dir: File, files: Map<String, Long>): Boolean {
    return try {
        val filesJson = org.json.JSONObject()
        var total = 0L
        for ((name, size) in files) {
            filesJson.put(name, size)
            total += size
        }
        val root = org.json.JSONObject()
            .put("plainTotal", total)
            .put("files", filesJson)
        hlsMetaFile(dir).writeText(root.toString())
        true
    } catch (_: Exception) {
        false
    }
}

/** §4.3 downloaded check for the encrypted tree: meta present, the
 * master listed, and every listed file present at exactly
 * plaintext size + 28 (12-byte IV + 16-byte GCM tag). A segment that
 * fails the GCM tag later, at open, fails playback explicitly and
 * the tree is purged there — the same level the book flow uses
 * (size at rest, header/tag verified at open). */

fun WataniLibraryRepository.isHlsEncTreeValid(item: LibraryItem): Boolean =
    getLibraryHlsEncDir(item).let { dir ->
        dir.exists() && readHlsMeta(dir)?.let { meta ->
            val masterName = getLibraryHlsEncMasterFile(item).name
            meta.containsKey(masterName) && meta.all { (name, plainSize) ->
                val f = File(dir, name)
                f.exists() && f.length() == plainSize + WataniRepository.ENCRYPTED_OVERHEAD_BYTES
            }
        } == true
    }

internal fun WataniLibraryRepository.hlsDirTotalBytes(dir: File): Long =
    if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
