package sy.medpro.watani.ui.firstaid

import sy.medpro.watani.data.FirstAidUnitPackageDto

/** Step-row builders of [faUnitSteps] (detekt cure, batch 5.3
 * follow-up): each branch of the timeline is its own builder so
 * the host stays a flat dispatch. Row texts verbatim. */

/** The single session row (integration sessions). */
internal fun faSessionStepRow(
    pack: FirstAidUnitPackageDto,
    trainDone: Boolean
): FaStepRowData {
    val rows = mutableListOf<FaStepRowData>()
    rows += FaStepRowData(
        FaStage.TRAINING, "اختبار الجلسة",
        "${pack.quiz.orEmpty().size} سؤالًا — جلسة تكامل للمفعّلين بالكود",
        if (trainDone) FaStepState.DONE else FaStepState.NOW,
        if (trainDone) "منجزة" else "ابدأ"
    )
    return rows.single()
}

/** The four Step-2 rows: precheck, reference, training, exit. */
internal fun faStep2StepRows(
    pack: FirstAidUnitPackageDto,
    progress: FaProgressSnapshot
): List<FaStepRowData> {
    val trainDone = progress.trainDone
    val exitFraction = progress.exitFraction
    val exitDone = progress.exitDone
    val rows = mutableListOf<FaStepRowData>()
    rows += FaStepRowData(
        FaStage.PRECHECK, "اختبار المدخل",
        "${pack.precheck.orEmpty().size} أسئلة تقيس جاهزيتك قبل بدء الوحدة",
        if (progress.preDone) FaStepState.DONE else FaStepState.NOW,
        if (progress.preDone) "منجز" else "ابدأ"
    )
    rows += FaStepRowData(
        FaStage.REFERENCE, "المرجع",
        "نص الدروس كاملًا مع صناديق «اشرحها ببساطة» وجداول المقارنة",
        FaStepState.NOW, "اقرأ"
    )
    rows += FaStepRowData(
        FaStage.TRAINING, "التدريب",
        "${pack.quiz.orEmpty().size} سؤالًا سريريًا بتغذية راجعة فورية",
        if (trainDone) FaStepState.DONE else FaStepState.NOW,
        if (trainDone) "منجز" else "ابدأ"
    )
    rows += FaStepRowData(
        FaStage.EXIT, "اختبار الخروج",
        // 1.2.38: the exit check is openable directly like every
        // stage (no hard locks); ≥60% stays the DEFINITION of
        // completing the unit, not an opening gate.
        "${pack.exitcheck.orEmpty().size} أسئلة · موقوت ${FA_EXIT_TIME_SECONDS / SECONDS_PER_MINUTE} دقائق · النجاح بـ60% فأكثر يُحسب إتمامًا للوحدة",
        when {
            exitDone -> FaStepState.DONE
            else -> FaStepState.NOW
        },
        when {
            exitDone -> "ناجح ${((exitFraction ?: 0.0) * PERCENT_FACTOR).toInt()}%"
            else -> "ابدأ"
        }
    )
    return rows
}

/** The two rows of a plain (non-session, non-Step-2) unit. */
internal fun faStandardStepRows(
    pack: FirstAidUnitPackageDto,
    trainDone: Boolean
): List<FaStepRowData> {
    val rows = mutableListOf<FaStepRowData>()
    rows += FaStepRowData(
        FaStage.REFERENCE, "المرجع",
        "نص الدروس كاملًا مع صناديق «اشرحها ببساطة» والأشكال بأماكنها",
        FaStepState.NOW, "اقرأ"
    )
    rows += FaStepRowData(
        FaStage.TRAINING, "التدريب",
        "${pack.quiz.orEmpty().size} سؤالًا بتغذية راجعة فورية — إتمام التدريب يُحسب إتمامًا للوحدة، وكل المراحل قابلة للفتح مباشرة",
        if (trainDone) FaStepState.DONE else FaStepState.NOW,
        if (trainDone) "منجز" else "ابدأ"
    )
    return rows
}

/** The optional rows: interactive and glossary, when present. */
internal fun faExtraStepRows(
    pack: FirstAidUnitPackageDto
): List<FaStepRowData> {
    val rows = mutableListOf<FaStepRowData>()
    if (pack.interactive != null) {
        rows += FaStepRowData(
            FaStage.INTERACTIVE, "التفاعليات",
            "حالة متفرعة وتمارين ترتيب وجداول مقارنة",
            FaStepState.NOW, "العب"
        )
    }
    if (pack.glossary.orEmpty().isNotEmpty()) {
        rows += FaStepRowData(
            FaStage.GLOSSARY, "القاموس",
            "${pack.glossary.orEmpty().size} مصطلحًا بمقابله الإنجليزي وشرحه",
            FaStepState.NOW, "تصفح"
        )
    }
    return rows
}
