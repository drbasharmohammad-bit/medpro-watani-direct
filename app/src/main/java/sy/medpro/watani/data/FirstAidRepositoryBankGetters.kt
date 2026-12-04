package sy.medpro.watani.data

/**
 * Bank getters of [FirstAidRepository], moved verbatim out of the
 * class (batch 5.7 TooManyFunctions cure) as same-package extension
 * functions — every call site keeps its receiver shape.
 */
/**
 * UWorld enrichment for one subject (build 1.2.63): responder
 * statistics + original explanation/attached figures, keyed by the
 * published question id. Dormant files — requested only by the
 * UWorld quiz and the First Aid bank layer.
 */
suspend fun FirstAidRepository.getUworldEnrichment(subjectName: String): UworldEnrichFileDto? =
    getFirstAidSection("uwenrich/$subjectName.json", UworldEnrichFileDto::class.java)
/**
 * UWorld English originals for one subject (build 1.2.65): the
 * proven English stem/options/explanation per published
 * question id, from the uworlden sidecar files. Requested only
 * by the UWorld quiz, like the enrichment beside it.
 */
suspend fun FirstAidRepository.getUworldEnglish(subjectName: String): UworldEnglishFileDto? =
    getFirstAidSection("uworlden/$subjectName.json", UworldEnglishFileDto::class.java)
/** First Aid Step 1 practice bank: index, per-subject files, links. */
suspend fun FirstAidRepository.getStep1BankIndex(): Step1BankIndexDto? =
    getFirstAidSection("firstaid/step1bank/index.json", Step1BankIndexDto::class.java)
suspend fun FirstAidRepository.getStep1BankSubject(code: String): Step1BankSubjectDto? =
    getFirstAidSection("firstaid/step1bank/$code.json", Step1BankSubjectDto::class.java)
suspend fun FirstAidRepository.getStep1BankLinks(): Step1BankLinksDto? =
    getFirstAidSection("firstaid/step1bank/links.json", Step1BankLinksDto::class.java)
/** Step 2 unit/section links into the published UWorld bank. */
suspend fun FirstAidRepository.getStep2BankLinks(): Step2BankLinksDto? =
    getFirstAidSection("firstaid/step2bank_links.json", Step2BankLinksDto::class.java)
