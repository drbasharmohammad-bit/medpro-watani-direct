package sy.medpro.watani.data

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale

/**
 * Arabic only (owner order 2026-12-28): the Kurdish
 * interface was removed entirely — files, dictionary
 * and language key. The interface is Arabic, RTL.
 */
object AppLanguage {
    val ARABIC: Locale = Locale.forLanguageTag("ar")

    fun layoutDirection(): LayoutDirection = LayoutDirection.Rtl

    fun wrap(context: Context): Context {
        // Clear any stored language choice from older builds.
        context.getSharedPreferences("app_language", Context.MODE_PRIVATE)
            .edit().clear().apply()
        val config = Configuration(context.resources.configuration)
        config.setLocale(ARABIC)
        config.setLayoutDirection(ARABIC)
        return context.createConfigurationContext(config)
    }

    fun tr(text: String): String = text
}

/** Short alias used at interface render sites. */
fun tr(text: String): String = AppLanguage.tr(text)
