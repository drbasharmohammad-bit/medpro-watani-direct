package sy.medpro.watani.data

import java.io.File

/** Batch 5.1: the outcome of the pre-fetch phase of
 * downloadAuscultationClip — a finished result when the clip
 * is already whole or the fetch failed, plus the working
 * files the install phase needs. */
internal class AuscultationClipFetch(
    val finished: Result<File>?,
    val targetFile: File,
    val tempFile: File,
    val expectedSize: Long
)
