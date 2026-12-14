@file:Suppress("LongMethod", "MagicNumber")

package sy.medpro.watani.ui.mascot

import sy.medpro.watani.ui.mascot.MeedoCategory.CHARGED_FULL
import sy.medpro.watani.ui.mascot.MeedoCategory.CHARGING
import sy.medpro.watani.ui.mascot.MeedoCategory.DARK
import sy.medpro.watani.ui.mascot.MeedoCategory.DAY_STREAK
import sy.medpro.watani.ui.mascot.MeedoCategory.FACE_DOWN_WAKE
import sy.medpro.watani.ui.mascot.MeedoCategory.FLIP
import sy.medpro.watani.ui.mascot.MeedoCategory.HUG
import sy.medpro.watani.ui.mascot.MeedoCategory.LIGHT_WAKE
import sy.medpro.watani.ui.mascot.MeedoCategory.NEAR
import sy.medpro.watani.ui.mascot.MeedoCategory.SHAKE
import sy.medpro.watani.ui.mascot.MeedoCategory.TILT
import sy.medpro.watani.ui.mascot.MeedoCategory.WALKING
import sy.medpro.watani.ui.mascot.MeedoClipKind.HELLO
import sy.medpro.watani.ui.mascot.MeedoClipKind.IDLE
import sy.medpro.watani.ui.mascot.MeedoClipKind.LISTEN
import sy.medpro.watani.ui.mascot.MeedoClipKind.TALK
import sy.medpro.watani.ui.mascot.MeedoClipKind.YES
import sy.medpro.watani.ui.mascot.MeedoEffect.BOLT
import sy.medpro.watani.ui.mascot.MeedoEffect.HEART
import sy.medpro.watani.ui.mascot.MeedoEffect.JUMP
import sy.medpro.watani.ui.mascot.MeedoEffect.LAMP
import sy.medpro.watani.ui.mascot.MeedoEffect.LEAF_DANCE
import sy.medpro.watani.ui.mascot.MeedoEffect.NONE
import sy.medpro.watani.ui.mascot.MeedoEffect.SLIDE
import sy.medpro.watani.ui.mascot.MeedoEffect.SPARKLE
import sy.medpro.watani.ui.mascot.MeedoEffect.SPIN
import sy.medpro.watani.ui.mascot.MeedoEffect.WOBBLE
import sy.medpro.watani.ui.mascot.MeedoEffect.ZZZ

/**
 * World-side scenes for «ميدو»: the phone's own sensors (shake,
 * tilt, flip, face-down sleep, dark + her lamp, light returning,
 * nearness, hug, charging, walking) and the study-day streak.
 * Sensors only — no blow/microphone scene exists here and none
 * may be added (owner cancelled it 2026-12-13). Every line has a
 * fully feminine form for female-doctors mode.
 */
internal fun meedoWorldDrafts(): List<MeedoDraft> =
    shakeDrafts() + tiltFlipDrafts() + lightDrafts() + nearHugDrafts() +
        chargingWalkingDrafts() + dayStreakDrafts()

private fun shakeDrafts(): List<MeedoDraft> {
    val fx = listOf(WOBBLE, SPIN, WOBBLE)
    fun pool(level: Int, vararg pairs: Pair<String, String>) =
        meedoPool(SHAKE, level, LISTEN, CatState.SHAKEN, fx, *pairs)
    // Levels: 1 mild, 2 strong, 3 violent, 4 second episode,
    // 5 third episode, 6 fourth episode and beyond.
    return pool(
        1,
        "هزيتني حيل!" to "هزيتني حيل يا دكتورة!",
        "هزيتني حيل، وأوراقي اهتزت معي" to
            "هزيتني حيل، وأوراقي اهتزت معي يا بطلة",
        "هزيتني حيل! أنا ميدو ولسّا مبتسمة لك" to
            "هزة وصلتني! أنا ميدو ولسّا مبتسمة لكِ"
    ) + pool(
        2,
        "هزيتني حيل! يا ساتر، دوّختني" to
            "هزيتني حيل! يا ساتر، دوّختيني يا دكتورة",
        "هزيتني حيل بقوة! عم أتمايل يمين وشمال" to
            "هزة قوية! عم أتمايل يمين وشمال معكِ",
        "هزيتني حيل حتى دار رأسي الصغير" to
            "هزيتني حيل حتى دار رأسي الصغير يا دكتورة"
    ) + pool(
        3,
        "هزيتني حيل حيل حيل! عيوني صارت نجوم" to
            "هزيتني حيل حيل حيل! عيوني صارت نجوم يا دكتورة",
        "هزيتني حيل كالزلزال! أنا ميدو وعم أتشبّث بأوراقي" to
            "زلزال! أنا ميدو وعم أتشبّث بأوراقي يا بطلة",
        "هزيتني حيل بعنف! الدنيا عم تدور حولي" to
            "هزة عنيفة! الدنيا عم تدور حولي معكِ"
    ) + pool(
        4,
        "مرة ثانية؟ هزيتني حيل، صرت أدوخ وأضحك سوا" to
            "مرة ثانية؟ هزيتني حيل، صرت أدوخ وأضحك سوا معكِ",
        "هزة ثانية! صرت أعرف لعبتك يا بطل" to
            "هزة ثانية! صرت أعرف لعبتكِ يا بطلة",
        "رجعت تهزني؟ أنا ميدو ولسّا صامدة وعم أضحك" to
            "رجعتِ تهزيني؟ أنا ميدو ولسّا صامدة وعم أضحك"
    ) + pool(
        5,
        "ثالث مرة! أنا ميدو مو خلاط، هزيتني حيل" to
            "ثالث مرة! أنا ميدو مو خلاط، هزيتني حيل يا دكتورة",
        "ثلاث هزات! أوراقي صارت مروحة من الدوران" to
            "ثلاث هزات! أوراقي صارت مروحة من الدوران معكِ",
        "ثالثة ثابتة، ودوختي ثابتة معها" to
            "ثالثة ثابتة، ودوختي ثابتة معها يا دكتورة"
    ) + pool(
        6,
        "خلاص خلاص! هزيتني حيل ورأسي عم يدور، رحمتك" to
            "خلاص خلاص! هزيتني حيل ورأسي عم يدور، رحمتكِ يا دكتورة",
        "هزات كثيرة! أنا ميدو وعم أطلب هدنة ضاحكة" to
            "هزات كثيرة! أنا ميدو وعم أطلب هدنة ضاحكة معكِ",
        "دوّختني على الآخر، بس ضحكتك بتستاهل" to
            "دوّختيني على الآخر، بس ضحكتكِ بتستاهل يا بطلة"
    )
}

private fun tiltFlipDrafts(): List<MeedoDraft> {
    val tilt = meedoPool(
        TILT, 1, HELLO, CatState.GIGGLE, listOf(SLIDE, WOBBLE, SLIDE),
        "عم أميل معك… ثبّتني قبل ما أنزلق" to
            "عم أميل معكِ… ثبّتيني قبل ما أنزلق يا دكتورة",
        "الأرض مائلة! أنا ميدو وعم أتشبّث فيك" to
            "الأرض مائلة! أنا ميدو وعم أتشبّث فيكِ",
        "ميلانك وصلني، عم أنزلق بلطف ولسّا مبتسمة لك" to
            "ميلانكِ وصلني، عم أنزلق بلطف ولسّا مبتسمة لكِ",
        "عم أنزلق على مهل، امسكني بنظرتك" to
            "عم أنزلق على مهل، امسكيني بنظرتكِ يا دكتورة",
        "ميلان لطيف، وأوراقي عم تميل معك" to
            "ميلان لطيف، وأوراقي عم تميل معكِ",
        "الدنيا مالت، وأنا ملت معها ضاحكة" to
            "الدنيا مالت، وأنا ملت معها ضاحكة يا بطلة"
    )
    val flip = meedoPool(
        FLIP, 1, YES, CatState.FLIPPED, listOf(SPIN, WOBBLE, SPARKLE),
        "قلبتني! الدنيا صارت بالمقلوب وأنا لسّا شايفتك" to
            "قلبتيني! الدنيا صارت بالمقلوب وأنا لسّا شايفتكِ يا دكتورة",
        "بالمقلوب؟ أنا ميدو، حتى بالمقلوب معك" to
            "بالمقلوب؟ أنا ميدو، حتى بالمقلوب معكِ",
        "انقلبت الدنيا، وأوراقي صارت تحت ورأسي فوق بالمقلوب" to
            "انقلبت الدنيا، وأوراقي صارت تحت ورأسي فوق بالمقلوب يا دكتورة",
        "بالمقلوب وعم أضحك، هيك أنا دايماً معك" to
            "بالمقلوب وعم أضحك، هيك أنا دايماً معكِ",
        "قلبة كاملة! دوّختني وفرّحتني بنفس الوقت" to
            "قلبة كاملة! دوّختيني وفرّحتيني بنفس الوقت",
        "شايف الدنيا من تحت؟ أنا شايفتك من كل الجهات" to
            "شايفة الدنيا من تحت؟ أنا شايفتكِ من كل الجهات يا بطلة"
    )
    val faceDown = meedoPool(
        FACE_DOWN_WAKE, 1, IDLE, CatState.SLEEPY, listOf(ZZZ, LAMP, NONE),
        "كنت نايمة على وجهي… صحّيتني، يلا نكمل" to
            "كنت نايمة على وجهي… صحّيتيني، يلا نكمل يا دكتورة",
        "نمت على وجهي وصحيت على صوتك، أهلاً فيك" to
            "نمت على وجهي وصحيت على صوتكِ، أهلاً فيكِ",
        "غفوة صغيرة على وجهي، وهلق رجعت لك صاحية" to
            "غفوة صغيرة على وجهي، وهلق رجعت لكِ صاحية يا بطلة",
        "كنت عم أحلم بالأسئلة، وصحّيتني بنص الحلم" to
            "كنت عم أحلم بالأسئلة، وصحّيتيني بنص الحلم",
        "نومة على الوجه وصحصحت، أوراقي لسّا نعسانة شوي" to
            "نومة على الوجه وصحصحت، أوراقي لسّا نعسانة شوي يا دكتورة",
        "رفعتني من نومي، فابتسمت لك قبل ما أفتح عيوني" to
            "رفعتيني من نومي، فابتسمت لكِ قبل ما أفتح عيوني"
    )
    return tilt + flip + faceDown
}

private fun lightDrafts(): List<MeedoDraft> {
    val dark = meedoPool(
        DARK, 1, IDLE, CatState.SLEEPY, listOf(LAMP, ZZZ, LAMP),
        "الضو خافت… شغّلت مصباحي ولسّا معك، بس عيوني عم تغمض" to
            "الضو خافت… شغّلت مصباحي ولسّا معكِ، بس عيوني عم تغمض يا دكتورة",
        "ظلام لطيف… مصباحي بإيدي وعم أنعس، قرّب الضو شوي" to
            "ظلام لطيف… مصباحي بإيدي وعم أنعس، قرّبي الضو شوي",
        "عتمة حولنا، ومصباحي الصغير عم ينوّر دربنا" to
            "عتمة حولنا، ومصباحي الصغير عم ينوّر دربنا يا دكتورة",
        "الضو راح، فشغّلت مصباحي وقعدت جنبك" to
            "الضو راح، فشغّلت مصباحي وقعدت جنبكِ",
        "ظلام وهدوء، عيوني ثقيلة بس قلبي صاحي معك" to
            "ظلام وهدوء، عيوني ثقيلة بس قلبي صاحي معكِ يا بطلة",
        "مصباحي عم يلمع بالعتمة، لا تخاف أنا هون" to
            "مصباحي عم يلمع بالعتمة، لا تخافي أنا هون"
    )
    val light = meedoPool(
        LIGHT_WAKE, 1, HELLO, CatState.WELCOME, listOf(SPARKLE, JUMP, LEAF_DANCE),
        "رجع الضو! صحصحت، أهلاً فيك من جديد" to
            "رجع الضو! صحصحت، أهلاً فيكِ من جديد يا دكتورة",
        "نور رجع، وأوراقي فتحت معه" to "نور رجع، وأوراقي فتحت معه يا بطلة",
        "شمس صغيرة دخلت، فقفزت من الفرح" to
            "شمس صغيرة دخلت، فقفزت من الفرح معكِ",
        "الضو رجع وصحّاني، يلا نكمل بقوة" to
            "الضو رجع وصحّاني، يلا نكمل بقوة يا دكتورة",
        "أطفأت مصباحي، نورك بيكفيني" to "أطفأت مصباحي، نوركِ بيكفيني",
        "صباح جديد بنص اليوم! أنا ميدو وصاحية تماماً" to
            "صباح جديد بنص اليوم! أنا ميدو وصاحية تماماً معكِ"
    )
    return dark + light
}

private fun nearHugDrafts(): List<MeedoDraft> {
    val near = meedoPool(
        NEAR, 1, TALK, CatState.NEAR, listOf(WOBBLE, SPARKLE, JUMP),
        "قرّبت كثير! شايفتك، هيهي" to "قرّبتِ كثير! شايفتكِ، هيهي يا دكتورة",
        "وجهك قرّب مني… أنا ميدو، ما بخاف منك" to
            "وجهكِ قرّب مني… أنا ميدو، ما بخاف منكِ",
        "قربك فاجأني، أوراقي اهتزت" to "قربكِ فاجأني، أوراقي اهتزت يا بطلة",
        "صرت قريب كثير، عم أبتسم لك من قريب" to
            "صرتِ قريبة كثير، عم أبتسم لكِ من قريب",
        "هيهي، أنفك قريب من أوراقي" to "هيهي، أنفكِ قريب من أوراقي يا دكتورة",
        "قربك دافئ، ابقَ قريب وادرس معي" to
            "قربكِ دافئ، ابقي قريبة وادرسي معي"
    )
    // Every hug line purrs (خررر) — the hug IS the purr.
    val hug = meedoPool(
        HUG, 1, YES, CatState.HUGGED, listOf(HEART, LEAF_DANCE, SPARKLE),
        "خررر خررر… حضنك دافئ، أنا ميدو وبحبك" to
            "خررر خررر… حضنكِ دافئ، أنا ميدو وبحبكِ يا دكتورة",
        "خررر… أوراقي عم ترقص، لا تتركني بسرعة، هيك أحلى دراسة" to
            "خررر… أوراقي عم ترقص، لا تتركيني بسرعة، هيك أحلى دراسة معكِ يا دكتورة",
        "خررر… حضن ثاني؟ أوراقي عم ترقص أعلى من صوتي" to
            "خررر… حضن ثاني؟ أوراقي عم ترقص أعلى من صوتي يا دكتورة",
        "خررر… حضنك وصل قلبي الصغير، شكراً يا بطل" to
            "خررر… حضنكِ وصل قلبي الصغير، شكراً يا دكتورة",
        "خررر… عم أذوب بالحضن، أوراقي صارت قلوب" to
            "خررر… عم أذوب بالحضن، أوراقي صارت قلوب معكِ يا دكتورة",
        "خررر… حضن طويل ولطيف، هيك بتتجدد طاقتي" to
            "خررر… حضن طويل ولطيف، هيك بتتجدد طاقتي يا دكتورة"
    )
    return near + hug
}

private fun chargingWalkingDrafts(): List<MeedoDraft> {
    val charging = meedoPool(
        CHARGING, 1, YES, CatState.CHARGING, listOf(BOLT, SPARKLE, JUMP),
        "عم تشحن؟ أنا كمان عم أشحن طاقتي جنبك" to
            "عم تشحنين؟ أنا كمان عم أشحن طاقتي جنبكِ يا دكتورة",
        "وصل الشاحن! طاقتنا عم ترجع سوا" to
            "وصل الشاحن! طاقتنا عم ترجع سوا يا دكتورة",
        "كهرباء وصلت، وأوراقي عم تلمع نشاطاً" to
            "كهرباء وصلت، وأوراقي عم تلمع نشاطاً معكِ",
        "نشحن ونرتاح شوي، وبعدها ننطلق" to
            "نشحن ونرتاح شوي، وبعدها ننطلق يا بطلة"
    )
    val full = meedoPool(
        CHARGED_FULL, 1, YES, CatState.CHARGING, listOf(SPARKLE, BOLT, SPIN),
        "اكتمل الشحن! بطاريتك مليانة وطاقتي مليانة، يلا نكسر الأسئلة" to
            "اكتمل الشحن! بطاريتكِ مليانة وطاقتي مليانة، يلا نكسر الأسئلة يا دكتورة",
        "شحن كامل! أنا ميدو وبكامل طاقتي معك" to
            "شحن كامل! أنا ميدو وبكامل طاقتي معكِ",
        "بطارية مليانة وقلب مليان حماس، يلا بينا" to
            "بطارية مليانة وقلب مليان حماس، يلا بينا يا بطلة",
        "اكتملنا شحناً وفرحاً، الأسئلة ناطرتنا" to
            "اكتملنا شحناً وفرحاً، الأسئلة ناطرتنا يا دكتورة"
    )
    val walking = meedoPool(
        WALKING, 1, TALK, CatState.WALKING, listOf(JUMP, LEAF_DANCE, SPARKLE),
        "عم نمشي سوا! خطواتك صارت خطواتي، أنا ميدو معك بكل خطوة" to
            "عم نمشي سوا! خطواتكِ صارت خطواتي، أنا ميدو معكِ بكل خطوة",
        "مشي ودراسة؟ عم أتمشى جنبك وأراجع بذهني" to
            "مشي ودراسة؟ عم أتمشى جنبكِ وأراجع بذهني يا دكتورة",
        "خطواتك عم تهزني بلطف، كمّل مشي وكمّل دراسة" to
            "خطواتكِ عم تهزني بلطف، كمّلي مشي وكمّلي دراسة",
        "عم نمشي ونفكر سوا، أحلى مراجعة هيك" to
            "عم نمشي ونفكر سوا، أحلى مراجعة هيك يا بطلة",
        "مشيتك نشيطة، وأوراقي عم تتمايل مع إيقاعك" to
            "مشيتكِ نشيطة، وأوراقي عم تتمايل مع إيقاعكِ",
        "خطوة خطوة نحو الهدف، وأنا ميدو على كتفك" to
            "خطوة خطوة نحو الهدف، وأنا ميدو على كتفكِ يا دكتورة"
    )
    return charging + full + walking
}

private fun dayStreakDrafts(): List<MeedoDraft> {
    // Tiers: 0 none, 1 one day, 2 two, 3 three-four, 4 five-six,
    // 5 week-plus, 6 two-weeks-plus, 7 month-plus. "{days}" is
    // replaced with the Arabic day count when spoken.
    fun pool(level: Int, vararg pairs: Pair<String, String>) = meedoPool(
        DAY_STREAK, level, YES, CatState.STREAK,
        listOf(SPARKLE, JUMP), *pairs
    )
    return pool(
        0,
        "أنا ميدو! اليوم أول يوم بسلسلتك، حلّ كم سؤال ونبدأ العدّ سوا" to
            "أنا ميدو! اليوم أول يوم بسلسلتكِ، حلّي كم سؤال ونبدأ العدّ سوا",
        "سلسلتك ناطرة أول خطوة، وأنا ناطرتك معها" to
            "سلسلتكِ ناطرة أول خطوة، وأنا ناطرتكِ معها يا دكتورة"
    ) + pool(
        1,
        "يوم واحد من الدراسة! بداية السلسلة، بكرا منخليها يومين" to
            "يوم واحد من الدراسة! بداية السلسلة، بكرا منخليها يومين يا دكتورة",
        "أول يوم انكتب بسلسلتك، وأنا ميدو فرحانة فيه" to
            "أول يوم انكتب بسلسلتكِ، وأنا ميدو فرحانة فيه معكِ"
    ) + pool(
        2,
        "يومان ورا بعض! ابتسامتي كبرت، كمّل لثلاثة" to
            "يومان ورا بعض! ابتسامتي كبرت، كمّلي لثلاثة",
        "يومين متتاليين، السلسلة بلّشت تمسك" to
            "يومين متتاليين، السلسلة بلّشت تمسك يا دكتورة"
    ) + pool(
        3,
        "{days} متتالية! عم أقفز، لا توقف هون" to
            "{days} متتالية! عم أقفز، لا توقفي هون",
        "{days} ورا بعض، أوراقي عم ترقص كل صباح" to
            "{days} ورا بعض، أوراقي عم ترقص كل صباح يا بطلة"
    ) + pool(
        4,
        "{days} بلا انقطاع! صرت عادة، وأنا عم أضحك كل يوم أكثر" to
            "{days} بلا انقطاع! صرتِ عادة، وأنا عم أضحك كل يوم أكثر",
        "{days} متتالية، قربنا من الأسبوع الكامل" to
            "{days} متتالية، قربنا من الأسبوع الكامل يا دكتورة"
    ) + pool(
        5,
        "{days} متتالية! أسبوع كامل وأكثر، أنت وحش دراسة" to
            "{days} متتالية! أسبوع كامل وأكثر، أنتِ وحش دراسة",
        "{days} بلا ما تنقطع، أنا ميدو وعم أدوّر فخراً" to
            "{days} بلا ما تنقطع، أنا ميدو وعم أدوّر فخراً فيكِ"
    ) + pool(
        6,
        "{days}! سلسلتك صارت أسطورة، وأنا ميدو شاهدة عليها" to
            "{days}! سلسلتكِ صارت أسطورة، وأنا ميدو شاهدة عليها",
        "{days} متتالية، هذا التزام الأوائل بعينه" to
            "{days} متتالية، هذا التزام الأوائل بعينه يا دكتورة"
    ) + pool(
        7,
        "{days} متتالية! ما عاد في شي يوقفك، ولا يوقفني عن الاحتفال فيك" to
            "{days} متتالية! ما عاد في شي يوقفكِ، ولا يوقفني عن الاحتفال فيكِ",
        "{days} من الدراسة المتواصلة، أنت فخر ميدو" to
            "{days} من الدراسة المتواصلة، أنتِ فخر ميدو يا بطلة"
    )
}
