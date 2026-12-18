@file:Suppress("LongParameterList") // 1.2.85 new-feature UI/logic bundles; reviewed against detekt report.

package sy.medpro.watani.ui.medsearch

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * تشغيل بحث «بحث طبي عالمي»: نجاح يحفظ الرد الخام على التلفون،
 * وفشل شبكي يعرض النسخة المحفوظة من نفس البحث إن وجدت.
 */

internal fun runNameSearch(
    state: MedSearchState,
    scope: CoroutineScope,
    context: Context,
    tab: MedSearchTab,
    rawQuery: String
) {
    val query = rawQuery.trim()
    if (query.isEmpty()) return
    state.phase = MedSearchPhase.Loading
    val user = FirebaseAuth.getInstance().currentUser
    scope.launch {
        state.phase = when (tab) {
            MedSearchTab.DRUGS -> phaseFrom(
                MedSearchApi.searchDrugs(user, query), context, tab, query,
                MedSearchParser::parseDrugs
            ) { MedSearchPhase.Drugs(it, false) }
            MedSearchTab.RESEARCH -> phaseFrom(
                MedSearchApi.searchResearch(user, query), context, tab, query,
                MedSearchParser::parseResearch
            ) { MedSearchPhase.Research(it, false) }
            MedSearchTab.RARE -> phaseFrom(
                MedSearchApi.searchRare(user, query), context, tab, query,
                MedSearchParser::parseRare
            ) { MedSearchPhase.Rare(it, false) }
        }
        state.history = MedSearchCache.history(context)
    }
}

internal fun runSignsSearch(
    state: MedSearchState,
    scope: CoroutineScope,
    context: Context,
    signs: List<SignTerm>
) {
    if (signs.isEmpty()) return
    state.phase = MedSearchPhase.Loading
    val user = FirebaseAuth.getInstance().currentUser
    val cacheQuery = "signs:" + signs.joinToString(",") { it.id }
    scope.launch {
        state.phase = phaseFrom(
            MedSearchApi.searchRareBySigns(user, signs.map { it.id }),
            context, MedSearchTab.RARE, cacheQuery,
            MedSearchParser::parseRare, recordHistory = false
        ) { MedSearchPhase.Rare(it, false) }
    }
}

/**
 * نجاح: يحفظ الرد الخام على التلفون ويعرضه. فشل شبكي: يعرض
 * النسخة المحفوظة من نفس البحث إن وجدت، وإلا حالة الخطأ.
 */
private fun <T> phaseFrom(
    outcome: MedSearchOutcome<T>,
    context: Context,
    tab: MedSearchTab,
    query: String,
    parse: (String?) -> MedSearchEnvelope<T>?,
    recordHistory: Boolean = true,
    phase: (List<T>) -> MedSearchPhase
): MedSearchPhase = when (outcome) {
    is MedSearchOutcome.Success -> {
        MedSearchCache.save(context, tab, query, outcome.rawBody, recordHistory)
        phase(outcome.envelope.results)
    }
    is MedSearchOutcome.Failure -> {
        val saved = MedSearchCache.load(context, tab, query)?.let(parse)
        if (saved != null && outcome.error != MedSearchError.NotSignedIn) {
            cachedPhase(tab, saved)
        } else {
            MedSearchPhase.Failed(outcome.error)
        }
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T> cachedPhase(tab: MedSearchTab, saved: MedSearchEnvelope<T>): MedSearchPhase =
    when (tab) {
        MedSearchTab.DRUGS -> MedSearchPhase.Drugs(saved.results as List<DrugResult>, true)
        MedSearchTab.RESEARCH -> MedSearchPhase.Research(saved.results as List<ResearchResult>, true)
        MedSearchTab.RARE -> MedSearchPhase.Rare(saved.results as List<RareResult>, true)
    }
