package sy.medpro.watani.data

/**
 * The access badge of one bank-subject card (1.2.89): what a
 * NON-activated student sees on the subject lists so the free
 * section is unmistakable — «مجاني» on the three free national
 * subjects (القلبية / التوليد / الكلية والشوارد, [FreeBankSubjects])
 * and «للمفعّلين» with a lock on every activation subject,
 * dawrat questions included in full. An activated student sees
 * NO badge at all: once the code is in, every free/paid detail
 * disappears from the lists.
 */
enum class SubjectAccessBadge { FREE, ACTIVATED_ONLY, NONE }

/**
 * Pure badge classification for a subject-list path, unit-tested.
 * The free badge is the national bank only (`questions/` +
 * `questions_en/` free subjects): a free-named subject inside
 * `dawrat_jami3at/` is a dawra question file and stays
 * «للمفعّلين» like every dawrat path. Non-bank cards (cases,
 * library) carry no badge.
 */
fun accessBadgeForSubject(path: String, activated: Boolean): SubjectAccessBadge {
    if (activated) return SubjectAccessBadge.NONE
    val rel = path.trim().trimStart('/')
    return when {
        WorkerContentGate.isDawratLockedPath(rel) ->
            SubjectAccessBadge.ACTIVATED_ONLY
        (rel.startsWith("questions/") || rel.startsWith("questions_en/")) &&
            FreeBankSubjects.isFreeBankPath(rel) ->
            SubjectAccessBadge.FREE
        rel.startsWith("questions/") || rel.startsWith("questions_en/") ||
            rel.startsWith("uworld/") ->
            SubjectAccessBadge.ACTIVATED_ONLY
        else -> SubjectAccessBadge.NONE
    }
}
