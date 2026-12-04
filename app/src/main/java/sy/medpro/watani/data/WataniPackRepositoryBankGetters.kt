package sy.medpro.watani.data

/**
 * UWorld / First Aid bank getters of [WataniPackRepository], moved verbatim
 * out of the class (D16-A TooManyFunctions cure, CI run 47375187208) as
 * same-package extension functions — every call site keeps its receiver shape.
 */

/**
 * UWorld enrichment for one subject (build 1.2.63): responder
 * statistics + original explanation/attached figures, keyed by the
 * published question id. Dormant files — requested only by the
 * UWorld quiz and the First Aid bank layer.
 */
suspend fun WataniPackRepository.getUworldEnrichment(subjectName: String): UworldEnrichFileDto? =
    host.firstAid.getFirstAidSection("uwenrich/$subjectName.json", UworldEnrichFileDto::class.java)

/**
 * UWorld English originals for one subject (build 1.2.65): the
 * proven English stem/options/explanation per published
 * question id, from the uworlden sidecar files. Requested only
 * by the UWorld quiz, like the enrichment beside it.
 */
suspend fun WataniPackRepository.getUworldEnglish(subjectName: String): UworldEnglishFileDto? =
    host.firstAid.getFirstAidSection("uworlden/$subjectName.json", UworldEnglishFileDto::class.java)

/** First Aid Step 1 practice bank: index, per-subject files, links. */
suspend fun WataniPackRepository.getStep1BankIndex(): Step1BankIndexDto? =
    host.firstAid.getFirstAidSection("firstaid/step1bank/index.json", Step1BankIndexDto::class.java)

suspend fun WataniPackRepository.getStep1BankSubject(code: String): Step1BankSubjectDto? =
    host.firstAid.getFirstAidSection("firstaid/step1bank/$code.json", Step1BankSubjectDto::class.java)

suspend fun WataniPackRepository.getStep1BankLinks(): Step1BankLinksDto? =
    host.firstAid.getFirstAidSection("firstaid/step1bank/links.json", Step1BankLinksDto::class.java)

/** Step 2 unit/section links into the published UWorld bank. */
suspend fun WataniPackRepository.getStep2BankLinks(): Step2BankLinksDto? =
    host.firstAid.getFirstAidSection("firstaid/step2bank_links.json", Step2BankLinksDto::class.java)
