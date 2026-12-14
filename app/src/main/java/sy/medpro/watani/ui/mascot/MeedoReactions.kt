@file:Suppress("MagicNumber", "LongParameterList", "CyclomaticComplexMethod")

package sy.medpro.watani.ui.mascot

import kotlin.random.Random

/**
 * «ميدو» reaction catalogue (owner order 2026-12-13): around two
 * hundred ready reactions — a scene for everything. Every reaction
 * carries its own Arabic sentence in BOTH address forms (masculine
 * default, fully feminine for female-doctors mode), one of Sobo's
 * five original timeline clips, and one light extra effect (spin,
 * jump, wobble, white tear, sparkle, heart, lamp, bolt, Zzz, leaf
 * dance, slide). No blow/microphone reaction exists anywhere in
 * this catalogue and none may be added (owner cancelled it).
 *
 * Selection is a shuffle-bag per pool ([MeedoReactionPicker]):
 * random order, every line in a pool appears before any repeats,
 * and the same line never plays twice in a row — even across a
 * bag refill. Pure Kotlin, JVM-testable; the count and the
 * coverage of every category are proven by unit tests.
 */

/** Sobo's five original clips, played by the real Rive runtime (see MeedoSoboFigure). */
enum class MeedoClipKind { HELLO, YES, TALK, LISTEN, IDLE }

/** Light whole-body / overlay effect layered over the clip. */
enum class MeedoEffect {
    NONE, SPIN, JUMP, WOBBLE, TEAR, SPARKLE, HEART, LAMP, BOLT, ZZZ,
    LEAF_DANCE, SLIDE, NOD_BIG,
    // Body-acting (owner order): she performs her own words.
    STAR_EYES, DIZZY, SIT_DOWN, ONE_LEG, SWAY_FALL, GET_UP, BOW, CLAP_LEAVES
}

/** Every situation ميدو has a ready scene for. */
enum class MeedoCategory(val label: String) {
    CORRECT_STREAK("صواب متسلسل"),
    WRONG_STREAK("خطأ متسلسل"),
    TAP("نقرات"),
    SHAKE("هز"),
    TILT("ميلان"),
    FLIP("قلب الهاتف"),
    FACE_DOWN_WAKE("نوم على الوجه والاستيقاظ"),
    DARK("ظلام ومصباح"),
    LIGHT_WAKE("رجوع الضوء"),
    NEAR("قرب شديد"),
    HUG("حضن"),
    CHARGING("شحن"),
    CHARGED_FULL("اكتمال الشحن"),
    WALKING("مشي"),
    LONG_STUDY("دراسة طويلة"),
    DAY_STREAK("ستريك الأيام"),
    SESSION_START("بداية جلسة"),
    SESSION_END("نهاية جلسة"),
    ACHIEVEMENT("إنجازات"),
    SUPPORT("دعم وتشجيع"),
    COMFORT("مواساة وبكاء"),
    JOY("فرح ولف ودوران وقفز")
}

/**
 * One ready reaction. [level] is the count/tier inside its
 * category (streak count 1..10, tap count 1..5 where 5 means
 * «أكثر», shake tier, day-streak tier, session-end tier…).
 * [line] may contain "{days}" in DAY_STREAK templates.
 */
data class MeedoReaction(
    val id: Int,
    val category: MeedoCategory,
    val level: Int,
    val line: MeedoLine,
    val clip: MeedoClipKind,
    val effect: MeedoEffect,
    val state: CatState
)

/** Draft before the registry assigns the stable catalogue id. */
internal data class MeedoDraft(
    val category: MeedoCategory,
    val level: Int,
    val line: MeedoLine,
    val clip: MeedoClipKind,
    val effect: MeedoEffect,
    val state: CatState
)

/**
 * Compact pool builder for the line files: each pair is
 * masculine to feminine; effects cycle across the variants so
 * neighbouring lines never move identically.
 */
internal fun meedoPool(
    category: MeedoCategory,
    level: Int,
    clip: MeedoClipKind,
    state: CatState,
    effects: List<MeedoEffect>,
    vararg pairs: Pair<String, String>
): List<MeedoDraft> = pairs.mapIndexed { index, pair ->
    MeedoDraft(
        category = category,
        level = level,
        line = MeedoLine(pair.first, pair.second),
        clip = clip,
        effect = effects[index % effects.size],
        state = state
    )
}


/**
 * Body-acting map (owner order 2026-12-13): her words are
 * performed, never a generic move. «عيوني صارت نجوم» spins star
 * eyes, «هزيتني/دوّختني» shakes and dizzies her, sitting,
 * one-leg standing, swaying, falling and getting up each get
 * their own matched motion. Applied to every catalogue line by
 * its own wording, falling back to the pool effect.
 */
internal fun meedoActingEffect(line: String, fallback: MeedoEffect): MeedoEffect = when {
    listOf("نجوم", "عيوني", "عيونها").any { it in line } -> MeedoEffect.STAR_EYES
    listOf("دوّخ", "دوخ", "دايخة", "خلاط").any { it in line } -> MeedoEffect.DIZZY
    listOf("هزيتني", "هزّ", "رجّ").any { it in line } -> MeedoEffect.WOBBLE
    listOf("قعد", "اجلس", "اقعد", "جلوس").any { it in line } -> MeedoEffect.SIT_DOWN
    listOf("رجل وحدة", "رجل واحدة", "توازن").any { it in line } -> MeedoEffect.ONE_LEG
    listOf("وقع", "وقعت", "سقط", "طاحت").any { it in line } -> MeedoEffect.SWAY_FALL
    listOf("قوم", "قامت", "انهض", "وقفت").any { it in line } -> MeedoEffect.GET_UP
    listOf("تمايل", "ميلان", "مايلة").any { it in line } -> MeedoEffect.SLIDE
    listOf("لفّ", "دوران", "دوّار").any { it in line } -> MeedoEffect.SPIN
    listOf("قفز", "نطّ", "طير").any { it in line } -> MeedoEffect.JUMP
    listOf("دمعة", "بكي", "بكاء", "دموع").any { it in line } -> MeedoEffect.TEAR
    listOf("نوم", "نعس", "غفّ").any { it in line } -> MeedoEffect.ZZZ
    listOf("قلب", "حضن", "احتضان").any { it in line } -> MeedoEffect.HEART
    listOf("شحن", "طاقة", "بطارية").any { it in line } -> MeedoEffect.BOLT
    listOf("تصفيق", "صفّق", "برافو").any { it in line } -> MeedoEffect.CLAP_LEAVES
    listOf("انحناء", "تحية").any { it in line } -> MeedoEffect.BOW
    else -> fallback
}

/** The full catalogue, assembled from the two line files. */
object MeedoReactions {

    val ALL: List<MeedoReaction> =
        (meedoQuizDrafts() + meedoWorldDrafts()).mapIndexed { index, draft ->
            MeedoReaction(
                id = index,
                category = draft.category,
                level = draft.level,
                line = draft.line,
                clip = draft.clip,
                // JOY beyond ten is pure spin/jump/sparkle — the
                // acting override must not replace it (e.g. عيوني).
                effect = if (draft.category == MeedoCategory.JOY) {
                    draft.effect
                } else {
                    meedoActingEffect(draft.line.masculine, draft.effect)
                },
                state = draft.state
            )
        }

    fun pool(category: MeedoCategory, level: Int): List<MeedoReaction> =
        ALL.filter { it.category == category && it.level == level }

    fun category(category: MeedoCategory): List<MeedoReaction> =
        ALL.filter { it.category == category }

    /** Actual count per category — reported to the owner, tested. */
    fun counts(): Map<MeedoCategory, Int> =
        MeedoCategory.entries.associateWith { category(it).size }
}

/**
 * Shuffle-bag picker: random without immediate repetition.
 * One bag per pool key; a refill never starts with the line that
 * just played (when the pool has more than one line), so two
 * consecutive reactions from the same pool are never identical,
 * and every line in the pool is heard before any repeats.
 * [random] is injectable so tests are deterministic.
 */
class MeedoReactionPicker(private val random: Random = Random.Default) {

    private val bags = mutableMapOf<String, ArrayDeque<MeedoReaction>>()
    private val lastPickedId = mutableMapOf<String, Int>()

    fun pick(pool: List<MeedoReaction>): MeedoReaction {
        require(pool.isNotEmpty()) { "reaction pool must not be empty" }
        if (pool.size == 1) return pool.first()
        val key = pool.first().category.name + ":" + pool.first().level +
            ":" + pool.size
        val bag = bags.getOrPut(key) { ArrayDeque() }
        if (bag.isEmpty()) {
            val shuffled = pool.shuffled(random).toMutableList()
            val last = lastPickedId[key]
            if (last != null && shuffled.first().id == last) {
                // Swap the repeat away from the front of the new bag.
                val swapWith = shuffled.indexOfFirst { it.id != last }
                if (swapWith > 0) {
                    val tmp = shuffled[0]
                    shuffled[0] = shuffled[swapWith]
                    shuffled[swapWith] = tmp
                }
            }
            bag.addAll(shuffled)
        }
        val next = bag.removeFirst()
        lastPickedId[key] = next.id
        return next
    }
}
