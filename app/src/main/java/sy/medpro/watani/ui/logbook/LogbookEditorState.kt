package sy.medpro.watani.ui.logbook

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The logbook editor's snapshot state (batch 5.7 extraction: the
 * editor's remembered values, grouped so the form children stay
 * within the parameter budget; initial values are the editor's
 * own, verbatim). */
internal class LogbookEditorState(entry: LogbookEntry) {
    var draft by mutableStateOf(entry)
    var expanded by mutableStateOf(false)
    var tagInput by mutableStateOf("")
    // قذارة حقيقية: هل حرّر المستخدم فعلًا بجلسة المحرّر هذه؟ التفريغ
    // الأخير مشروط بها — إغلاق بلا تحرير يجب أن يُبقي أي نسخة أحدث
    // استبدلها جلبٌ أثناء العرض (مراجعة مستقلة N2).
    var dirty by mutableStateOf(false)
}
