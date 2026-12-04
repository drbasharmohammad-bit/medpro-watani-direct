package sy.medpro.watani.ui.osce

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import sy.medpro.watani.data.ProcedureDto
import sy.medpro.watani.data.ProcedureStepDto
import sy.medpro.watani.ui.skills.SkillsProgress

/**
 * The ordering trainer's state: the shuffled pool, the student's
 * placement and the scored result, with the reset + scoring
 * operations (the trainer composable's old local state, held in
 * one remembered object).
 */
internal class ProcedureTrainerState(val procedure: ProcedureDto) {
    val ordered: List<ProcedureStepDto> = procedure.orderedSteps()
    val total: Int = ordered.size

    var pool by mutableStateOf<List<ProcedureStepDto>>(emptyList())
    var placed by mutableStateOf<List<ProcedureStepDto>>(emptyList())
    var result by mutableStateOf<OrderingScore?>(null)

    fun resetTrainer() {
        var shuffled = ordered.shuffled()
        if (total > 2) {
            var guard = 0
            while (shuffled == ordered && guard < SHUFFLE_GUARD_MAX) {
                shuffled = ordered.shuffled()
                guard++
            }
        }
        pool = shuffled
        placed = emptyList()
        result = null
    }

    fun unplace(step: ProcedureStepDto) {
        placed = placed - step
        pool = pool + step
    }

    fun place(step: ProcedureStepDto) {
        pool = pool - step
        placed = placed + step
    }

    fun check(context: Context) {
        val correctOrders = ordered.map { it.order ?: 0 }
        val studentOrders = placed.map { it.order ?: 0 }
        val critical = ordered.filter { it.critical == true }.map { it.order ?: 0 }.toSet()
        val sc = ProcedureScoring.score(correctOrders, studentOrders, critical)
        result = sc
        procedure.id?.let { SkillsProgress.recordProcedureAttempt(context, it, sc.percent) }
    }
}
