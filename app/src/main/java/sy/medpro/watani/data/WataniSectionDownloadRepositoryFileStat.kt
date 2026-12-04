package sy.medpro.watani.data

/**
 * The section-file stat helper of [WataniSectionDownloadRepository],
 * moved verbatim out of the class as a same-package extension
 * function (D16-A/B pattern) — fix for the single Detekt finding of
 * CI run 47402131752 on 81e72a6: `TooManyFunctions:
 * WataniSectionDownloadRepository — 11 functions, threshold 11`.
 * The class was born exactly at the threshold; moving this one
 * member out drops its member count to 10, the proven safe margin.
 *
 * Why this function: it is the member least coupled to the class's
 * private state — its body uses only the already-`internal`
 * [WataniSectionDownloadRepository.getSectionFile] through the
 * receiver. It touches neither the private `moshi`, nor the private
 * companion `BANK_SECTION_PREFIXES`, nor `host`, so no
 * private -> internal widening is needed; and it contains no catch,
 * so no §1.1 catch-convention cover has to be re-established for it.
 *
 * Call-site scan (main+test+androidTest): the only direct caller is
 * the one-line delegate `WataniRepository.sectionFileSizeBytes`
 * (`sectionDownloads.sectionFileSizeBytes(path)`, same package — the
 * extension resolves with no import); every other surface
 * (HomeScreen.kt:246) calls that host delegate, untouched. Name,
 * signature and visibility are unchanged.
 */

    /** 1.2.70 M8: on-disk size of a downloaded section file (0 when
     * absent) — the downloads surfaces show it so a student can see
     * what each section costs on the device. A stat call only. */
fun WataniSectionDownloadRepository.sectionFileSizeBytes(path: String): Long {
        val file = getSectionFile(path)
        return if (file.exists()) file.length() else 0L
    }
