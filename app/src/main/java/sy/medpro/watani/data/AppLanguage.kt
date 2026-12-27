package sy.medpro.watani.data

import java.util.Locale

/**
 * 1.2.110 Kurdish UI preparation (owner order: prepare only).
 *
 * The interface translation structure is ready: core UI strings
 * live in res/values/strings.xml (Arabic default) with Kurmanji
 * (Latin Hawar alphabet, Syrian/Rojava usage) in
 * res/values-ku/strings.xml. Medical terms, organs and drugs stay
 * English/Latin in Kurdish text. National questions are NOT
 * translated.
 *
 * Nothing here is activated: there is no language picker and the
 * app language stays Arabic until the owner orders activation.
 * When he does, apply [KURDISH] via AppCompat per-app language /
 * createConfigurationContext and migrate hardcoded UI strings to
 * the ui_* resources screen by screen.
 */
object AppLanguage {
    val ARABIC: Locale = Locale.forLanguageTag("ar")
    val KURDISH: Locale = Locale.forLanguageTag("ku")

    /** Current interface language — Arabic until activation. */
    val current: Locale = ARABIC

    /** Kurdish is prepared but not offered to students yet. */
    const val KURDISH_ACTIVATED: Boolean = false
}
