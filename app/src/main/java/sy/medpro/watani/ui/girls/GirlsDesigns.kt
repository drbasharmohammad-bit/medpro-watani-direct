package sy.medpro.watani.ui.girls

import androidx.compose.ui.graphics.Color

/**
 * The 10 card design families (1.2.75), from
 * `~/workspace/medpro-watani/girls-cards/DESIGNS.md`.
 *
 * 1.2.77: families 1, 4, 6, 8 and 10 were corrected to the v3
 * previews the owner chose (AUDIT_1277 §2a) — the first version
 * had been copied from the v1 lists in DESIGNS.md instead.
 * Families 2, 3, 5, 7 and 9 already matched v3 and are untouched.
 *
 * Owner's direction (2026-12-06): CALM AND SIMPLE (هادي وبسيط) — a flat
 * single-colour background, no ornaments, no eyebrow label, generous
 * spacing. The DESIGNS.md gradients, petals, frames and glows are
 * deliberately NOT drawn: each family is one flat background colour,
 * one phrase colour and one small accent. Phrase [id] belongs to family
 * `(id - 1) / 10`, so the 10 phrases of a theme share their family and
 * the 100 (phrase, family) pairs are the 100 designs.
 */
data class GirlsDesignFamily(
    val index: Int,
    val nameAr: String,
    val nameEn: String,
    val background: Color,
    val text: Color,
    val accent: Color
)

// 1.2.75: the 30 colour literals below are the design data itself
// (DESIGNS.md, one flat background + text + accent per family, each
// used exactly once) - naming each of the 30 one-off hex values
// would triple the file for no gain; the names that matter (the
// family names) are already named. MagicNumber is suppressed on
// this object only.
@Suppress("MagicNumber")
object GirlsDesigns {
    private const val FAMILY_SIZE = 10

    val families: List<GirlsDesignFamily> = listOf(
        GirlsDesignFamily(
            index = 0,
            nameAr = "وردة الفجر",
            nameEn = "Dawn Rose",
            background = Color(0xFFF7C9D6),
            text = Color(0xFF7A2E4A),
            accent = Color(0xFFB8933F)
        ),
        GirlsDesignFamily(
            index = 1,
            nameAr = "ذهب وردي",
            nameEn = "Rose Gold",
            background = Color(0xFFFDF6EC),
            text = Color(0xFF7A2E4A),
            accent = Color(0xFFB8933F)
        ),
        GirlsDesignFamily(
            index = 2,
            nameAr = "قرمزي ملكي",
            nameEn = "Royal Crimson",
            background = Color(0xFFA4133C),
            text = Color(0xFFFFFFFF),
            accent = Color(0xFFD9BE7E)
        ),
        GirlsDesignFamily(
            index = 3,
            nameAr = "وردي ناعم",
            nameEn = "Soft Blush",
            background = Color(0xFFF9D5E0),
            text = Color(0xFF8A6D7B),
            accent = Color(0xFFB8933F)
        ),
        GirlsDesignFamily(
            index = 4,
            nameAr = "ماروني عميق",
            nameEn = "Deep Maroon",
            background = Color(0xFF5E1224),
            text = Color(0xFFFFFFFF),
            accent = Color(0xFFD9BE7E)
        ),
        GirlsDesignFamily(
            index = 5,
            nameAr = "فوشيا متوهج",
            nameEn = "Fuchsia Glow",
            background = Color(0xFFD63384),
            text = Color(0xFFFFFFFF),
            accent = Color(0xFFFFD54F)
        ),
        GirlsDesignFamily(
            index = 6,
            nameAr = "عاجي وذهبي",
            nameEn = "Ivory & Gold",
            background = Color(0xFFFDF8F0),
            text = Color(0xFF7A2E4A),
            accent = Color(0xFFC9A227)
        ),
        GirlsDesignFamily(
            index = 7,
            nameAr = "بنفسجي حالم",
            nameEn = "Dreamy Lavender",
            background = Color(0xFFEDE7F6),
            text = Color(0xFF5E35B1),
            accent = Color(0xFFC2185B)
        ),
        GirlsDesignFamily(
            index = 8,
            nameAr = "وردة ذهبية",
            nameEn = "Golden Rose",
            background = Color(0xFFFFF5E6),
            text = Color(0xFFC2185B),
            accent = Color(0xFFC9A227)
        ),
        GirlsDesignFamily(
            index = 9,
            nameAr = "شفق وردي",
            nameEn = "Pink Twilight",
            background = Color(0xFF4A235A),
            text = Color(0xFFFFFFFF),
            accent = Color(0xFFFFD54F)
        )
    )

    /** The design family of a phrase, by its 1-based phrase id. */
    fun familyForPhrase(phraseId: Int): GirlsDesignFamily =
        families[((phraseId - 1) / FAMILY_SIZE).coerceIn(0, families.size - 1)]
}
