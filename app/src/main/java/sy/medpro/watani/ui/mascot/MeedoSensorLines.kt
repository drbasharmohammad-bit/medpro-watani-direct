package sy.medpro.watani.ui.mascot

/**
 * Sensor lines for «ميدو», derived from the reaction catalogue
 * ([MeedoReactions]) so there is exactly one source of sentences.
 * Kept as the named access point the sensor tests use; the brain
 * itself picks scenes from the catalogue with a shuffle-bag.
 */
object MeedoSensorLines {

    private fun lines(category: MeedoCategory): List<MeedoLine> =
        MeedoReactions.category(category).map { it.line }

    val TILT_MESSAGES: List<MeedoLine> = lines(MeedoCategory.TILT)
    val FLIP_MESSAGES: List<MeedoLine> = lines(MeedoCategory.FLIP)
    val FACE_DOWN_WAKE_MESSAGE: MeedoLine =
        lines(MeedoCategory.FACE_DOWN_WAKE).first()
    val DARK_MESSAGES: List<MeedoLine> = lines(MeedoCategory.DARK)
    val LIGHT_WAKE_MESSAGE: MeedoLine =
        lines(MeedoCategory.LIGHT_WAKE).first()
    val NEAR_MESSAGES: List<MeedoLine> = lines(MeedoCategory.NEAR)
    val HUG_MESSAGES: List<MeedoLine> = lines(MeedoCategory.HUG)
    val CHARGING_MESSAGES: List<MeedoLine> = lines(MeedoCategory.CHARGING)
    val CHARGED_FULL_MESSAGE: MeedoLine =
        lines(MeedoCategory.CHARGED_FULL).first()
    val WALKING_MESSAGES: List<MeedoLine> = lines(MeedoCategory.WALKING)

    /** Every sensor line, for the feminine-mode completeness test. */
    val ALL_LINES: List<MeedoLine> =
        lines(MeedoCategory.SHAKE) + TILT_MESSAGES + FLIP_MESSAGES +
            lines(MeedoCategory.FACE_DOWN_WAKE) + DARK_MESSAGES +
            lines(MeedoCategory.LIGHT_WAKE) + NEAR_MESSAGES +
            HUG_MESSAGES + CHARGING_MESSAGES +
            lines(MeedoCategory.CHARGED_FULL) + WALKING_MESSAGES
}
