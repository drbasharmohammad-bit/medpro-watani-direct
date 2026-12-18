package sy.medpro.watani.ui.newtools

import sy.medpro.watani.data.NewToolKind
import sy.medpro.watani.data.ToolCaseDto

/**
 * Secondary line of a case-list card. Radiology shows the
 * request age/sex (presentation, no finding); every other tool
 * gets a neutral open-the-file line. Never the intro: radiology
 * intros describe the finding itself.
 */
internal fun caseListSubtitle(tool: NewToolKind, case: ToolCaseDto): String {
    val request = case.request
    if (tool != NewToolKind.RADIOLOGY || request == null) {
        return "اضغط لفتح الملف"
    }
    val sex = when (request.sex) {
        "male" -> "ذكر"
        "female" -> "أنثى"
        else -> null
    }
    val parts = listOfNotNull(request.age?.let { "العمر $it" }, sex)
    return if (parts.isEmpty()) "اضغط لفتح الملف" else parts.joinToString(" — ")
}
