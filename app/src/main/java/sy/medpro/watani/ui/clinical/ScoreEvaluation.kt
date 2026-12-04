package sy.medpro.watani.ui.clinical

// The evaluation half of the point-based score engine:
// evaluateScoreSpec + its ScoreEvaluation worker, moved
// verbatim from scoreCompute.kt (file-length gate) — the
// definition tables stay in scoreCompute.kt.

/**
 * يقيّم مقياساً نقطياً من اختيارات المستخدم.
 * selections: itemKey -> optionIndex ضمن خيارات ذلك البند.
 *
 * - specId غير معروف، أو مفتاح بند غريب، أو فهرس خارج المجال: Rejected.
 * - أكثر من اختيار واحد داخل مجموعة حصرية واحدة (exclusiveGroup): Rejected.
 * - الاكتمال: كل البنود العادية مختارة + بند واحد بالضبط من كل مجموعة حصرية.
 * - المقاييس ذات المراحل (Ranson وRockall): تُكمل المراحل بالترتيب؛ مرحلة
 *   أولى ناقصة = Rejected، ومرحلة لاحقة ناقصة بعد اكتمال سابقاتها = نتيجة
 *   جزئية بمجموع آخر مرحلة مكتملة، واختيار من مرحلة لاحقة قبل إكمال سابقة
 *   = Rejected. (إن بدأ المستخدم مرحلة لاحقة ولم يكملها، تُحتسب النتيجة
 *   الجزئية من المراحل المكتملة فقط ولا تُحتسب اختياراتها الجزئية.)
 * - خيار untestable (UN في NIHSS) يُعدّ مُجاباً بنقاط 0 ويُوثَّق في النص.
 */
fun evaluateScoreSpec(specId: String, selections: Map<String, Int>): CalcOutcome {
    return when (val def = clinicalScoreDefinitions[specId]) {
        null -> CalcOutcome.Rejected("مقياس غير معروف: $specId")
        else -> ScoreEvaluation.evaluateScoreWithDef(def, selections)
    }
}

private object ScoreEvaluation {

    fun evaluateScoreWithDef(def: ClinicalScoreDef, selections: Map<String, Int>): CalcOutcome {
        val itemsByKey = def.items.associateBy { it.key }
        val validationError = scoreValidationError(def, selections, itemsByKey)
        val stagedOutcome = if (validationError == null && def.stages.isNotEmpty()) {
            stagedScoreOutcome(def, selections, itemsByKey)
        } else {
            null
        }
        val exclusiveGroups = def.items.mapNotNull { it.exclusiveGroup }.distinct()
        val plainMissing = def.items.any { it.exclusiveGroup == null && it.key !in selections }
        val groupMissing = exclusiveGroups.any { g ->
            def.items.count { it.exclusiveGroup == g && it.key in selections } != 1
        }
        return when {
            validationError != null -> validationError
            stagedOutcome != null -> stagedOutcome
            plainMissing || groupMissing -> CalcOutcome.Rejected("لم يكتمل التقييم بعد — أكمل كل البنود لعرض الدرجة")
            else -> scoreResultValue(def, selections, itemsByKey)
        }
    }

    /** The first selection-validation failure, in the original check
     * order (unknown key, then out-of-range index, then exclusive-group
     * duplication), or null when every selection is valid. */
    private fun scoreValidationError(
        def: ClinicalScoreDef,
        selections: Map<String, Int>,
        itemsByKey: Map<String, ScoreItem>
    ): CalcOutcome.Rejected? {
        val unknownKey = selections.keys.firstOrNull { it !in itemsByKey }
        val invalidEntry = selections.entries.firstOrNull { (key, idx) ->
            val item = itemsByKey[key]
            item != null && idx !in item.options.indices
        }
        val exclusiveGroups = def.items.mapNotNull { it.exclusiveGroup }.distinct()
        val duplicatedGroup = exclusiveGroups.firstOrNull { group ->
            def.items.count { it.exclusiveGroup == group && it.key in selections } > 1
        }
        return when {
            unknownKey != null -> CalcOutcome.Rejected("بند غير معروف في هذا المقياس: $unknownKey")
            invalidEntry != null -> CalcOutcome.Rejected(
                "اختيار غير صالح للبند «${itemsByKey.getValue(invalidEntry.key).labelAr}»"
            )
            duplicatedGroup != null -> CalcOutcome.Rejected(
                "لا يمكن اختيار أكثر من بند واحد من مجموعة بنود بديلة — اختر بنداً واحداً فقط"
            )
            else -> null
        }
    }

    /** Points of one answered item (the original local pointsOf). */
    private fun scorePointsOf(
        itemsByKey: Map<String, ScoreItem>,
        selections: Map<String, Int>,
        key: String
    ): Int {
        val item = itemsByKey.getValue(key)
        return item.options[selections.getValue(key)].points
    }

    /** The staged-def outcome: a Rejected when a later stage was touched
     * before an earlier one completes (or the first stage is incomplete),
     * the partial-total Value at the first incomplete stage, or null when
     * every stage is complete. */
    private fun stagedScoreOutcome(
        def: ClinicalScoreDef,
        selections: Map<String, Int>,
        itemsByKey: Map<String, ScoreItem>
    ): CalcOutcome? {
        var outcome: CalcOutcome? = null
        var index = 0
        while (index < def.stages.size && outcome == null) {
            val stage = def.stages[index]
            if (scoreStageComplete(def, selections, stage)) {
                index++
            } else {
                val laterTouched = def.stages.drop(index + 1).any { scoreStageTouched(def, selections, it) }
                outcome = when {
                    laterTouched -> CalcOutcome.Rejected(
                        "اختيار من مرحلة لاحقة قبل إكمال المرحلة السابقة — أكمل التقييم بالترتيب"
                    )
                    index == 0 -> CalcOutcome.Rejected("أكمل التقييم")
                    else -> partialStageValue(def, selections, itemsByKey, index, stage)
                }
            }
        }
        return outcome
    }

    private fun scoreStageItems(def: ClinicalScoreDef, stage: String): List<ScoreItem> =
        def.items.filter { it.stage == stage }

    private fun scoreStageComplete(
        def: ClinicalScoreDef,
        selections: Map<String, Int>,
        stage: String
    ): Boolean {
        val items = scoreStageItems(def, stage)
        val plainOk = items.filter { it.exclusiveGroup == null }.all { it.key in selections }
        val groupsOk = items.mapNotNull { it.exclusiveGroup }.distinct().all { g ->
            items.count { it.exclusiveGroup == g && it.key in selections } == 1
        }
        return plainOk && groupsOk
    }

    private fun scoreStageTouched(
        def: ClinicalScoreDef,
        selections: Map<String, Int>,
        stage: String
    ): Boolean = scoreStageItems(def, stage).any { it.key in selections }

    /** The partial-total Value for the first incomplete stage (index > 0):
     * the subtotal of the completed stages, with the started-stage warning
     * when the student already picked items in the incomplete stage. */
    private fun partialStageValue(
        def: ClinicalScoreDef,
        selections: Map<String, Int>,
        itemsByKey: Map<String, ScoreItem>,
        index: Int,
        stage: String
    ): CalcOutcome.Value {
        val completedStages = def.stages.subList(0, index)
        val partialTotal = def.items
            .filter { it.stage != null && it.stage in completedStages && it.key in selections }
            .sumOf { scorePointsOf(itemsByKey, selections, it.key) }
        val lastStage = completedStages.last()
        val lastLabel = def.stageLabels[lastStage] ?: lastStage
        val sb = StringBuilder("نتيجة جزئية — مجموع ")
            .append(lastLabel).append(" = ").append(partialTotal)
        def.partialHint?.let { sb.append(" — ").append(it) }
        if (scoreStageTouched(def, selections, stage)) {
            // The user has started the incomplete stage: say plainly
            // that those partial picks are not in this subtotal yet,
            // instead of silently ignoring them.
            val stageLabel = def.stageLabels[stage] ?: stage
            sb.append(" — تنبيه: اختيارات «").append(stageLabel)
                .append("» الحالية جزئية ولم تُحتسب في هذا المجموع؛ أكملها لعرض الدرجة الكاملة.")
        }
        return CalcOutcome.Value(sb.toString())
    }

    /** The completed evaluation's result text (total + band + notes +
     * the UN documentation line), exactly as the original tail built it. */
    private fun scoreResultValue(
        def: ClinicalScoreDef,
        selections: Map<String, Int>,
        itemsByKey: Map<String, ScoreItem>
    ): CalcOutcome.Value {
        val pointsByKey: Map<String, Int> = selections.keys.associateWith {
            scorePointsOf(itemsByKey, selections, it)
        }
        val total = pointsByKey.values.sum()
        val bandText: String? = def.bandOverride?.invoke(total, pointsByKey)
            ?: def.bands.firstOrNull { total in it.minTotal..it.maxTotal }?.text

        val sb = StringBuilder(def.resultLabel).append(" = ").append(total)
        if (!bandText.isNullOrBlank()) sb.append(" — ").append(bandText)
        def.extraNote?.invoke(pointsByKey)?.let { sb.append(" ").append(it) }

        val unLabels = def.items.filter { item ->
            val idx = selections[item.key]
            idx != null && item.options[idx].untestable
        }.map { it.labelAr }
        if (unLabels.isNotEmpty()) {
            sb.append(" بنود غير قابلة للاختبار (UN) وُثّقت ولم تُحتسب في المجموع: ")
                .append(unLabels.joinToString("، "))
        }
        return CalcOutcome.Value(sb.toString())
    }
}
