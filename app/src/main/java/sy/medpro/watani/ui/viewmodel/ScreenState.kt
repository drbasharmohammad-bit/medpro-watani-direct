package sy.medpro.watani.ui.viewmodel

import sy.medpro.watani.data.ClinicalCaseDto
import sy.medpro.watani.data.QuestionDto
import sy.medpro.watani.data.QuizSectionSpan
import sy.medpro.watani.data.UworldEnglishDto
import sy.medpro.watani.data.UworldEnrichDto
import sy.medpro.watani.data.UworldStatsDto

sealed class ScreenState {
    object Home : ScreenState()
    data class TopicSelection(
        val path: String,
        val subjectName: String,
        /** 1.2.78: years-only subject — [path] IS the years file
         * (`dawrat_jami3at/<uni>_years/<subject>.json`) with no
         * parent shard, so the screen opens straight into the
         * years view with a null subject envelope. */
        val startInYears: Boolean = false
    ) : ScreenState()
    data class UniversitySubjects(val universityKey: String, val universityName: String) : ScreenState()
    data class Quiz(
        val title: String,
        val questions: List<QuestionDto>,
        /** Section path the quiz was opened from (share-card
         * subject-label fallback). */
        val sourcePath: String? = null,
        /** Envelope subject_name when known (share-card subject label). */
        val subjectName: String? = null,
        /** English-bank quizzes (questions_en/): stems/options render
         * LTR while chrome and explanations stay RTL (Nov 2026). */
        val ltr: Boolean = false,
        /** «دورة كاملة» (1.2.26): per-subject spans over the flat
         * question list of an assembled full-dawra quiz. Empty for
         * every ordinary quiz — QuizScreen then renders exactly as
         * before (no separators, no per-subject results card). */
        val sections: List<QuizSectionSpan> = emptyList(),
        /** UWorld enrichment (1.2.63): responder statistics + original
         * figures per question id, loaded only for uworld/ quizzes.
         * Empty for every other bank. */
        val enrichment: Map<String, UworldEnrichDto> = emptyMap(),
        /** Solve-rate stats (DESIGN.md §3.3 B2): live gateway aggregates
         * per question id — national + university + UWorld alike.
         * Empty when the gateway had no row for a question (or the user
         * is not activated / offline). */
        val questionStats: Map<String, UworldStatsDto> = emptyMap(),
        /** UWorld English sidecar (1.2.65): the proven English
         * original per question id (uworlden/), loaded only for
         * uworld/ quizzes. Questions without a record stay Arabic
         * in both views. Empty for every other bank. */
        val english: Map<String, UworldEnglishDto> = emptyMap(),
        /** The pristine Arabic question list of a UWorld quiz: the
         * language toggle re-derives the rendered list from it, so
         * switching back restores the Arabic exactly. */
        val baseQuestions: List<QuestionDto> = emptyList(),
        /** UWorld quiz display language (1.2.65): true = Arabic
         * (the default); false = English where a record exists. */
        val uwLangAr: Boolean = true
    ) : ScreenState()
    /** «دورة كاملة» (1.2.26): the named-dawra list, assembled from
     * the downloaded questions/ shards. */
    object FullDawraList : ScreenState()
    /** «أسئلة هامة جداً من دمشق» (1.2.104): the national
     * section's subject list over the bundled Damascus pack. */
    object DamascusImportant : ScreenState()
    /** «ادرس مع MEDBOSS» (1.2.109): server-only section. */
    object MedBoss : ScreenState()
    /** «دورة كاملة» (1.2.26): one dawra's assembly/coverage detail. */
    data class FullDawraDetail(val dawraName: String) : ScreenState()
    data class CasePlayer(val caseItem: ClinicalCaseDto) : ScreenState()
    /** «ادرس مع ميد برو» unit page opened from a quiz question's
     * «شرح فكرة هالسؤال» link (build 1.2.13) — the Library entry
     * point navigates inside LibraryScreen itself; this state is
     * only the cross-screen path from QuizScreen, and back returns
     * to the quiz through the shared back stack. */
    data class ConceptUnit(val unitId: String) : ScreenState()
}

