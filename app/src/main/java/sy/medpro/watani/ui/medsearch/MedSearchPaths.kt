package sy.medpro.watani.ui.medsearch

import java.net.URLEncoder
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * مسارات عقد «بحث طبي عالمي» مع الخادم وترجمة أكواد النقل —
 * دوال نقية مختبرة بوحدات (العقد في docs/MEDSEARCH_CONTRACT.md).
 */
object MedSearchPaths {

    private const val HTTP_NOT_FOUND = 404
    private const val HTTP_TOO_MANY = 429
    private const val RESULT_NO_TOKEN = -1
    private const val RESULT_NETWORK = -2

    /** مضيفات روابط المصدر المسموح فتحها من النتائج (https فقط). */
    private val SOURCE_HOSTS = setOf(
        "dailymed.nlm.nih.gov",
        "europepmc.org",
        "www.orpha.net",
        "orpha.net",
        "doi.org"
    )

    fun searchPath(tab: MedSearchTab, query: String): String =
        "/v1/medsearch/${tab.wireName}?q=${encode(query.trim())}"

    fun rareBySignsPath(signIds: List<String>): String =
        "/v1/medsearch/rare?signs=${encode(signIds.joinToString(","))}"

    fun signsPath(query: String): String =
        "/v1/medsearch/signs?q=${encode(query.trim())}"

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    /** Pure: may this source link be opened externally? */
    fun isSourceUrlAllowed(url: String?): Boolean {
        val parsed = url?.trim().orEmpty().toHttpUrlOrNull()
        return parsed != null &&
            parsed.scheme == "https" &&
            parsed.username.isEmpty() && parsed.password.isEmpty() &&
            parsed.host in SOURCE_HOSTS
    }

    /** Pure: transport code → the error the screen shows. */
    fun errorForCode(code: Int): MedSearchError = when (code) {
        RESULT_NO_TOKEN -> MedSearchError.NotSignedIn
        RESULT_NETWORK -> MedSearchError.Offline
        HTTP_NOT_FOUND -> MedSearchError.NotDeployed
        HTTP_TOO_MANY -> MedSearchError.RateLimited
        else -> MedSearchError.Upstream
    }
}
