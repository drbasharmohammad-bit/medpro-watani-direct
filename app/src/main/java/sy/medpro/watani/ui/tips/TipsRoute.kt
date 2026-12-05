package sy.medpro.watani.ui.tips

/**
 * «زوادة الطالب» (build 1.2.51) — tips from students, for students.
 *
 * Navigation is internal state (the drawer-screen pattern of this
 * app): Subjects → Subject (six sections) → Section (tip list) →
 * Add form / «إضافاتي». Premium identity: burgundy/gold on ivory,
 * clean cards with a light shadow (LibCard), no yellow UI.
 *
 * Cache standard (the doctor's professional-cache rule): every
 * screen paints its cached content FIRST (packs and the outbox are
 * read synchronously from disk), refreshes silently in the
 * background, and every loading state settles — content, or an
 * Arabic error with a retry. No endless spinners anywhere here.
 */

internal sealed interface TipsRoute {
    data object Subjects : TipsRoute
    data class Subject(val subject: String) : TipsRoute
    data class Section(val subject: String, val sectionId: String) : TipsRoute
    data class Add(val subject: String, val sectionId: String?) : TipsRoute
    data object Mine : TipsRoute
}
