@file:Suppress("TooGenericExceptionCaught", "SwallowedException") // 1.2.114 bundled pack fallback
package sy.medpro.watani.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Bundled-fallback and bare-array pack getters of [WataniPackRepository],
 * moved verbatim out of the class (D16-A TooManyFunctions cure, CI run
 * 47375187208) as same-package extension functions — every call site keeps
 * its receiver shape.
 */

/**
 * Bundled fallback (assets/ecg_sample.json): a small sample pack so
 * the ECG course opens and teaches even before the pipeline's real
 * ecg.json is published to the manifest. Used ONLY when neither the
 * downloaded pack nor a manifest download is available — the server
 * pack always wins when present.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// bundled-read catch is the S14/T24 host-class family cover, lost when
// this function left the class; the read is fail-closed — any failure
// returns null = «unavailable», the fallback of the same failure kind,
// and the caller falls back to the downloaded/server pack.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
@Volatile
private var bundledEcgCache: EcgEnvelope? = null

suspend fun WataniPackRepository.getBundledEcgEnvelope(): EcgEnvelope? =
    bundledEcgCache ?: withContext(Dispatchers.IO) {
        try {
            val jsonString = context.assets.open("ecg_sample.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            moshi.adapter(EcgEnvelope::class.java).fromJson(jsonString)
                .also { bundledEcgCache = it }
        } catch (e: Exception) {
            null
        }
    }

/**
 * Bundled first batch of the PTB-XL strip pack
 * (assets/ecg_ptbxl.json, CC BY 4.0): the trainer works offline
 * from first open; a downloaded server batch (same file name,
 * more strips) always wins when present.
 */
// Catch convention: same documented keep as getBundledEcgEnvelope
// above — fail-closed null, caller keeps the downloaded pack.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
@Volatile
private var bundledPtbxlCache: PtbxlEnvelope? = null

suspend fun WataniPackRepository.getBundledPtbxlEnvelope(): PtbxlEnvelope? =
    bundledPtbxlCache ?: withContext(Dispatchers.IO) {
        try {
            val jsonString = context.assets.open("ecg_ptbxl.json")
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
            moshi.adapter(PtbxlEnvelope::class.java).fromJson(jsonString)
                .also { bundledPtbxlCache = it }
        } catch (e: Exception) {
            null
        }
    }

/**
 * OSCE procedures pack (build 1.2.6): the downloaded
 * "osce_procedures.json" section file from sections_cache — a BARE
 * ARRAY of procedures (see SkillsModels), parsed leniently; null
 * when the pack has not been downloaded yet (the procedures wing
 * then pulls it through the manifest + downloadSection path, like
 * the OSCE stations screen).
 */
suspend fun WataniPackRepository.getOsceProcedures(): List<ProcedureDto>? =
    // Encrypted sections_cache (phase-2 hardening): the cached
    // path still reads through the central crypto point.
    getCachedPack("osce_procedures.json") {
        val listType = com.squareup.moshi.Types.newParameterizedType(
            List::class.java, ProcedureDto::class.java
        )
        moshi.adapter<List<ProcedureDto>>(listType).fromJson(it)
    }

/**
 * Bundled fallback (assets/osce_procedures_sample.json): one full
 * sample procedure so the procedures wing opens and teaches even
 * before the pipeline's real pack is published to the manifest.
 * Used ONLY when neither the downloaded pack nor a manifest
 * download is available — the server pack always wins when present.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// bundled-read catch is the S14/T24 host-class family cover, lost when
// this function left the class; the read is fail-closed — any failure
// returns null = «unavailable», the fallback of the same failure kind,
// and the caller falls back to the downloaded/server pack.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
suspend fun WataniPackRepository.getBundledOsceProcedures(): List<ProcedureDto>? = withContext(Dispatchers.IO) {
    try {
        val jsonString = context.assets.open("osce_procedures_sample.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val listType = com.squareup.moshi.Types.newParameterizedType(
            List::class.java, ProcedureDto::class.java
        )
        moshi.adapter<List<ProcedureDto>>(listType).fromJson(jsonString)
    } catch (e: Exception) {
        null
    }
}

/**
 * Dosing drills pack (build 1.2.6): the downloaded
 * "dosing_drills.json" section file from sections_cache — a BARE
 * ARRAY of drills (see SkillsModels); null when not downloaded yet
 * (the drills screen then pulls it through the manifest +
 * downloadSection path).
 */
suspend fun WataniPackRepository.getDosingDrills(): List<DosingDrillDto>? =
    // Encrypted sections_cache (phase-2 hardening): the cached
    // path still reads through the central crypto point.
    getCachedPack("dosing_drills.json") {
        val listType = com.squareup.moshi.Types.newParameterizedType(
            List::class.java, DosingDrillDto::class.java
        )
        moshi.adapter<List<DosingDrillDto>>(listType).fromJson(it)
    }

/**
 * Bundled fallback (assets/dosing_drills_sample.json): two sample
 * drills (adult + pediatric) used ONLY when neither the downloaded
 * pack nor a manifest download is available.
 */
// Catch convention (docs/CATCH_CONVENTION.md §1.1): documented keep — the
// bundled-read catch is the S14/T24 host-class family cover, lost when
// this function left the class; the read is fail-closed — any failure
// returns null = «unavailable», the fallback of the same failure kind,
// and the caller falls back to the downloaded/server pack.
@Suppress("SwallowedException", "TooGenericExceptionCaught")
suspend fun WataniPackRepository.getBundledDosingDrills(): List<DosingDrillDto>? = withContext(Dispatchers.IO) {
    try {
        val jsonString = context.assets.open("dosing_drills_sample.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val listType = com.squareup.moshi.Types.newParameterizedType(
            List::class.java, DosingDrillDto::class.java
        )
        moshi.adapter<List<DosingDrillDto>>(listType).fromJson(jsonString)
    } catch (e: Exception) {
        null
    }
}
