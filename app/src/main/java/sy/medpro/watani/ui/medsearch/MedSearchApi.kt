package sy.medpro.watani.ui.medsearch

import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.withTimeoutOrNull
import sy.medpro.watani.data.WorkerActivationApi

/**
 * عميل «بحث طبي عالمي» على بوابة watani-api الحالية نفسها:
 * نفس النقل المصادق بتوكن Firebase الذي تستخدمه بقية نقاط
 * /v1 (WorkerActivationApi.getFromWorker) — لا مفتاح جديد ولا
 * اتصال مباشر من التطبيق بالمصادر العالمية، فالكاش والحدود
 * على خادمنا كما اتفق.
 *
 * نقاط النهاية (العقد في docs/MEDSEARCH_CONTRACT.md):
 *  - GET /v1/medsearch/drugs?q=<drug name>
 *  - GET /v1/medsearch/research?q=<topic>
 *  - GET /v1/medsearch/rare?q=<disease name>
 *  - GET /v1/medsearch/rare?signs=HP:0001250,HP:0001249
 *  - GET /v1/medsearch/signs?q=<sign text>
 */
object MedSearchApi {

    private const val HTTP_OK = 200
    private const val TIMEOUT_MS = 30_000L

    private suspend fun <T> fetch(
        user: FirebaseUser?,
        path: String,
        parse: (String?) -> MedSearchEnvelope<T>?
    ): MedSearchOutcome<T> {
        val signedIn = user ?: return MedSearchOutcome.Failure(MedSearchError.NotSignedIn)
        val res = withTimeoutOrNull(TIMEOUT_MS) {
            WorkerActivationApi.getFromWorker(signedIn, path)
        }
        val envelope = if (res?.code == HTTP_OK) parse(res.body) else null
        return when {
            res == null -> MedSearchOutcome.Failure(MedSearchError.Offline)
            envelope != null -> MedSearchOutcome.Success(envelope, res.body.orEmpty())
            res.code == HTTP_OK -> MedSearchOutcome.Failure(MedSearchError.Upstream)
            else -> MedSearchOutcome.Failure(MedSearchPaths.errorForCode(res.code))
        }
    }

    suspend fun searchDrugs(
        user: FirebaseUser?,
        query: String
    ): MedSearchOutcome<DrugResult> =
        fetch(user, MedSearchPaths.searchPath(MedSearchTab.DRUGS, query), MedSearchParser::parseDrugs)

    suspend fun searchResearch(
        user: FirebaseUser?,
        query: String
    ): MedSearchOutcome<ResearchResult> =
        fetch(user, MedSearchPaths.searchPath(MedSearchTab.RESEARCH, query), MedSearchParser::parseResearch)

    suspend fun searchRare(
        user: FirebaseUser?,
        query: String
    ): MedSearchOutcome<RareResult> =
        fetch(user, MedSearchPaths.searchPath(MedSearchTab.RARE, query), MedSearchParser::parseRare)

    suspend fun searchRareBySigns(
        user: FirebaseUser?,
        signIds: List<String>
    ): MedSearchOutcome<RareResult> =
        fetch(user, MedSearchPaths.rareBySignsPath(signIds), MedSearchParser::parseRare)

    suspend fun searchSigns(
        user: FirebaseUser?,
        query: String
    ): MedSearchOutcome<SignTerm> =
        fetch(user, MedSearchPaths.signsPath(query), MedSearchParser::parseSigns)
}
