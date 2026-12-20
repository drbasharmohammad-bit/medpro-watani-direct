package sy.medpro.watani.data

/**
 * Section-pack getters of [WataniPackRepository], moved verbatim out of
 * the class (D16-A TooManyFunctions cure, CI run 47375187208) as same-package
 * extension functions — every call site keeps its receiver shape.
 */

suspend fun WataniPackRepository.getCasesEnvelope(): CasesEnvelope? =
    getCachedPack("cases.json") { moshi.adapter(CasesEnvelope::class.java).fromJson(it) }

// الحالات الألمانية (نقل 9 نوفمبر): نفس غلاف الحالات تمامًا، ملف مستقل.
suspend fun WataniPackRepository.getCasesDeEnvelope(): CasesEnvelope? =
    getCachedPack("cases_de.json") { moshi.adapter(CasesEnvelope::class.java).fromJson(it) }

suspend fun WataniPackRepository.getGuideEnvelope(): GuideEnvelope? =
    getCachedPack("guide.json") { moshi.adapter(GuideEnvelope::class.java).fromJson(it) }

suspend fun WataniPackRepository.getOsceEnvelope(): OsceEnvelope? =
    getCachedPack("osce.json") { moshi.adapter(OsceEnvelope::class.java).fromJson(it) }

suspend fun WataniPackRepository.getAuscultationEnvelope(): AuscultationEnvelope? = getCachedPack("auscultation.json") {
    moshi.adapter(AuscultationEnvelope::class.java).fromJson(it)
}

/**
 * ECG mini-course pack (1.2.4) — mirrors [getAuscultationEnvelope]
 * exactly: the downloaded "ecg.json" section file from
 * sections_cache, parsed leniently; null when the pack has not been
 * downloaded yet (the course screen then pulls it through the
 * manifest + downloadSection path, like the auscultation trainer).
 */
suspend fun WataniPackRepository.getEcgEnvelope(): EcgEnvelope? =
    // Encrypted sections_cache (phase-2 hardening): the cached
    // path still reads through the central crypto point.
    getCachedPack("ecg.json") { moshi.adapter(EcgEnvelope::class.java).fromJson(it) }

/**
 * PTB-XL real-strip pack of the ECG course — mirrors
 * [getEcgEnvelope] exactly: the downloaded "ecg_ptbxl.json"
 * section file from sections_cache, parsed leniently; null when
 * the server batch has not been downloaded yet (the trainer then
 * runs on the bundled first batch and pulls the server copy
 * through the same manifest + downloadSection path).
 */
suspend fun WataniPackRepository.getPtbxlEnvelope(): PtbxlEnvelope? =
    getCachedPack("ecg_ptbxl.json") { moshi.adapter(PtbxlEnvelope::class.java).fromJson(it) }

/** «الأسئلة الداعمة» pack (1.2.92) — mirrors [getPtbxlEnvelope]
 * exactly: the downloaded "parallel_questions.json" section file
 * from sections_cache; null until the first download lands (the
 * simulator setup then pulls it through PackDownloadManager with
 * visible progress and a retry button). */
suspend fun WataniPackRepository.getParallelEnvelope(): ParallelEnvelope? =
    getCachedPack(ParallelEnvelope.PACK_PATH) {
        moshi.adapter(ParallelEnvelope::class.java).fromJson(it)
    }

suspend fun WataniPackRepository.getDdxEnvelope(): DdxEnvelope? =
    getCachedPack("ddx.json") { moshi.adapter(DdxEnvelope::class.java).fromJson(it) }

suspend fun WataniPackRepository.getReverseEnvelope(): ReverseEnvelope? =
    getCachedPack("reverse.json") { moshi.adapter(ReverseEnvelope::class.java).fromJson(it) }
