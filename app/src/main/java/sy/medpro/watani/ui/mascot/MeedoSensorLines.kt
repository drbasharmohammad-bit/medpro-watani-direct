package sy.medpro.watani.ui.mascot

/**
 * Every spoken sensor line for «ميدو», masculine and feminine
 * (female-doctors mode) side by side. Split from MeedoSensorBrain
 * for the 800-line file gate; the brain picks from here.
 */
object MeedoSensorLines {

    val TILT_MESSAGES: List<MeedoLine> = listOf(
        MeedoLine(
            "عم أميل معك… ثبّتني قبل ما أنزلق",
            "عم أميل معكِ… ثبّتيني قبل ما أنزلق يا دكتورة"
        ),
        MeedoLine(
            "الأرض مائلة! أنا ميدو وعم أتشبّث فيك",
            "الأرض مائلة! أنا ميدو وعم أتشبّث فيكِ"
        ),
        MeedoLine(
            "ميلانك وصلني، عم أنزلق بلطف ولسّا مبتسمة لك",
            "ميلانكِ وصلني، عم أنزلق بلطف ولسّا مبتسمة لكِ"
        )
    )

    val FLIP_MESSAGES: List<MeedoLine> = listOf(
        MeedoLine(
            "قلبتني! الدنيا صارت بالمقلوب وأنا لسّا شايفتك",
            "قلبتيني! الدنيا صارت بالمقلوب وأنا لسّا شايفتكِ يا دكتورة"
        ),
        MeedoLine(
            "بالمقلوب؟ أنا ميدو، حتى بالمقلوب معك",
            "بالمقلوب؟ أنا ميدو، حتى بالمقلوب معكِ"
        )
    )

    val FACE_DOWN_WAKE_MESSAGE = MeedoLine(
        "كنت نايمة على وجهي… صحّيتني، يلا نكمل",
        "كنت نايمة على وجهي… صحّيتيني، يلا نكمل يا دكتورة"
    )

    val DARK_MESSAGES: List<MeedoLine> = listOf(
        MeedoLine(
            "الضو خافت… شغّلت مصباحي ولسّا معك، بس عيوني عم تغمض",
            "الضو خافت… شغّلت مصباحي ولسّا معكِ، بس عيوني عم تغمض يا دكتورة"
        ),
        MeedoLine(
            "ظلام لطيف… مصباحي بإيدي وعم أنعس، قرّب الضو شوي",
            "ظلام لطيف… مصباحي بإيدي وعم أنعس، قرّبي الضو شوي"
        )
    )

    val LIGHT_WAKE_MESSAGE = MeedoLine(
        "رجع الضو! صحصحت، أهلاً فيك من جديد",
        "رجع الضو! صحصحت، أهلاً فيكِ من جديد يا دكتورة"
    )

    val NEAR_MESSAGES: List<MeedoLine> = listOf(
        MeedoLine(
            "قرّبت كثير! شايفتك، هيهي",
            "قرّبتِ كثير! شايفتكِ، هيهي يا دكتورة"
        ),
        MeedoLine(
            "وجهك قرّب مني… أنا ميدو، ما بخاف منك",
            "وجهكِ قرّب مني… أنا ميدو، ما بخاف منكِ"
        )
    )


    val HUG_MESSAGES: List<MeedoLine> = listOf(
        MeedoLine(
            "خررر خررر… حضنك دافئ، أنا ميدو وبحبك",
            "خررر خررر… حضنكِ دافئ، أنا ميدو وبحبكِ يا دكتورة"
        ),
        MeedoLine(
            "أوراقي عم ترقص… لا تتركني بسرعة، هيك أحلى دراسة",
            "أوراقي عم ترقص… لا تتركيني بسرعة، هيك أحلى دراسة معكِ"
        ),
        MeedoLine(
            "حضن ثاني؟ أوراقي عم ترقص أعلى من صوتي",
            "حضن ثاني؟ أوراقي عم ترقص أعلى من صوتي يا دكتورة"
        )
    )

    val CHARGING_MESSAGES: List<MeedoLine> = listOf(
        MeedoLine(
            "عم تشحن؟ أنا كمان عم أشحن طاقتي جنبك",
            "عم تشحنين؟ أنا كمان عم أشحن طاقتي جنبكِ يا دكتورة"
        ),
        MeedoLine(
            "وصل الشاحن! طاقتنا عم ترجع سوا",
            "وصل الشاحن! طاقتنا عم ترجع سوا يا دكتورة"
        )
    )

    val CHARGED_FULL_MESSAGE = MeedoLine(
        "اكتمل الشحن! بطاريتك مليانة وطاقتي مليانة، يلا نكسر الأسئلة",
        "اكتمل الشحن! بطاريتكِ مليانة وطاقتي مليانة، يلا نكسر الأسئلة يا دكتورة"
    )

    val WALKING_MESSAGES: List<MeedoLine> = listOf(
        MeedoLine(
            "عم نمشي سوا! خطواتك صارت خطواتي، أنا ميدو معك بكل خطوة",
            "عم نمشي سوا! خطواتكِ صارت خطواتي، أنا ميدو معكِ بكل خطوة"
        ),
        MeedoLine(
            "مشي ودراسة؟ عم أتمشى جنبك وأراجع بذهني",
            "مشي ودراسة؟ عم أتمشى جنبكِ وأراجع بذهني يا دكتورة"
        )
    )

    /** Every sensor line, for the feminine-mode completeness test. */
    val ALL_LINES: List<MeedoLine> =
        TILT_MESSAGES + FLIP_MESSAGES + DARK_MESSAGES + NEAR_MESSAGES +
            HUG_MESSAGES + CHARGING_MESSAGES + WALKING_MESSAGES +
            listOf(FACE_DOWN_WAKE_MESSAGE, LIGHT_WAKE_MESSAGE, CHARGED_FULL_MESSAGE) +
            listOf(
                MeedoSensorBrain.shakeLine(MeedoSensorBrain.SHAKE_PEAK_THRESHOLD, 1),
                MeedoSensorBrain.shakeLine(MeedoSensorBrain.SHAKE_STRONG, 1),
                MeedoSensorBrain.shakeLine(MeedoSensorBrain.SHAKE_VIOLENT, 1),
                MeedoSensorBrain.shakeLine(MeedoSensorBrain.SHAKE_PEAK_THRESHOLD, 2),
                MeedoSensorBrain.shakeLine(MeedoSensorBrain.SHAKE_PEAK_THRESHOLD, 3),
                MeedoSensorBrain.shakeLine(MeedoSensorBrain.SHAKE_PEAK_THRESHOLD, 4)
            )
}
