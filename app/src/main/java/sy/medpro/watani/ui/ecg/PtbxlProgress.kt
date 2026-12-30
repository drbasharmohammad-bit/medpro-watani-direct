package sy.medpro.watani.ui.ecg

// PTB-XL trainer progress, as extensions on EcgProgressStore (the
// store class stays under detekt's TooManyFunctions cap, exactly
// like the guided-step extensions in EcgProgressStore.kt). Same
// on-device SharedPreferences, fully offline: best session score,
// lifetime answered/correct counts, and the set of strips the
// student has already read (so the home card can show coverage).

fun EcgProgressStore.ptbxlBestScore(): Int = prefs.getInt("ptbxl_best", 0)

fun EcgProgressStore.recordPtbxlSession(score: Int) {
    if (score > ptbxlBestScore()) {
        prefs.edit().putInt("ptbxl_best", score).apply()
    }
}

fun EcgProgressStore.ptbxlAnswered(): Int = prefs.getInt("ptbxl_answered", 0)

fun EcgProgressStore.ptbxlCorrect(): Int = prefs.getInt("ptbxl_correct", 0)

fun EcgProgressStore.recordPtbxlAnswer(stripId: String?, correct: Boolean) {
    val seen = prefs.getStringSet("ptbxl_seen", emptySet()) ?: emptySet()
    prefs.edit()
        .putInt("ptbxl_answered", ptbxlAnswered() + 1)
        .putInt("ptbxl_correct", ptbxlCorrect() + if (correct) 1 else 0)
        .putStringSet(
            "ptbxl_seen",
            if (stripId == null) seen else seen + stripId
        )
        .apply()
}

fun EcgProgressStore.ptbxlSeenCount(): Int =
    (prefs.getStringSet("ptbxl_seen", emptySet()) ?: emptySet()).size

internal fun EcgProgressStore.ptbxlSeenIds(): Set<String> =
    prefs.getStringSet("ptbxl_seen", emptySet()) ?: emptySet()

internal fun EcgProgressStore.savePtbxlSession(session: PtbxlSavedSession) {
    prefs.edit().putString("ptbxl_saved_session", session.encode()).apply()
}

internal fun EcgProgressStore.loadPtbxlSession(): PtbxlSavedSession? =
    PtbxlSavedSession.decode(prefs.getString("ptbxl_saved_session", null))

internal fun EcgProgressStore.clearPtbxlSession() {
    prefs.edit().remove("ptbxl_saved_session").apply()
}
