package sy.medpro.watani.data

/**
 * Tools activation gate (doctor's order 27 Nov 2026): every tool in
 * the Tools section grants [DEFAULT_FREE_LIMIT] free uses per student
 * (per tool, counted separately), and beyond that it is for activated
 * students only — the same philosophy as the cases gate (10 free).
 * The limit is adjustable from the gateway config (`toolsFreeLimit`)
 * without an app update.
 *
 * What counts as ONE use is defined per tool in [ToolDef.usageKind]:
 * - COMPLETION: a completed result (a finished calculation, a
 *   started focus session, a finished case/station, a completed
 *   review session, a saved logbook entry, a started exam) — opening
 *   the tool without completing consumes nothing.
 * - ENTRY: the tool is a pure reference/lookup, so opening it IS the
 *   completed use.
 *
 * Offline rule (binding): an activated student is never blocked —
 * activation is a persisted local fact, so [decide] takes the local
 * activation state and needs no network. Free counts are local-first
 * and sync through the user doc as a monotonic map (never decreases).
 */
enum class ToolUsageKind { COMPLETION, ENTRY }

data class ToolDef(
    val id: String,
    /** The drawer/tile title this tool routes by. */
    val title: String,
    val usageKind: ToolUsageKind,
    /** Arabic definition of one use, for the build record. */
    val usageDefinition: String,
    /**
     * 1.2.83 — free forever, never gated, never counted (radiology
     * only: the Radiopaedia CC BY-NC-SA 3.0 licence forbids any
     * paywall, owner order). No activation check, no free-use
     * counter, in any payment mode.
     */
    val freeForever: Boolean = false
)

object ToolGate {
    const val DEFAULT_FREE_LIMIT = 10

    val TOOLS: List<ToolDef> = listOf(
        ToolDef("ddx_trainer", "مدرّب التشخيص التفريقي", ToolUsageKind.COMPLETION, "بدء حالة تدريبية واحدة (فتحها من قائمة المدرّب)"),
        ToolDef("flip_it", "اقلبها", ToolUsageKind.COMPLETION, "إنهاء جولة لعب واحدة حتى ظهور نتيجتها"),
        ToolDef("german_cases", "الحالات الألمانية", ToolUsageKind.COMPLETION, "إنهاء حالة ألمانية واحدة حتى كشف تشخيصها وشرحها"),
        ToolDef("emergency_room", "غرفة الطوارئ", ToolUsageKind.COMPLETION, "بدء حالة مناوبة إسعافية واحدة"),
        ToolDef("exam_simulator", "محاكاة الامتحان", ToolUsageKind.COMPLETION, "بدء امتحان محاكاة واحد مولّد"),
        ToolDef("osce", "محطات OSCE", ToolUsageKind.COMPLETION, "بدء محطة OSCE واحدة (فتحها من قائمة المحطات)"),
        ToolDef("dosing_trainer", "مدرب الجرعات", ToolUsageKind.COMPLETION, "إنهاء جلسة تدريب جرعات واحدة حتى نتيجتها"),
        ToolDef("ecg_course", "القلب والإصغاء", ToolUsageKind.COMPLETION, "فتح شريط تخطيط/وحدة تدريب واحدة من الكورس"),
        ToolDef("calculators", "الحاسبات الطبية", ToolUsageKind.COMPLETION, "حساب منجز واحد يظهر نتيجته"),
        ToolDef("labs_abg", "المختبرات وغازات الدم", ToolUsageKind.ENTRY, "فتح المرجع (الاطلاع هو الاستخدام المكتمل لمرجع سريع)"),
        ToolDef("algorithms", "خوارزميات التدبير", ToolUsageKind.ENTRY, "فتح المرجع (الاطلاع هو الاستخدام المكتمل لمرجع سريع)"),
        ToolDef("first_lines", "الخطوط العلاجية الأولى", ToolUsageKind.ENTRY, "فتح المرجع (الاطلاع هو الاستخدام المكتمل لمرجع سريع)"),
        ToolDef("syndromes", "موسوعة المتلازمات", ToolUsageKind.ENTRY, "فتح المرجع (الاطلاع هو الاستخدام المكتمل لمرجع سريع)"),
        // 1.2.82 (أمر الدكتور): «بنك أخطائي» + «سجل أخطائي
        // والاختبارات» + «المراجعة الذكية Anki» أداة واحدة
        // «أخطائي» — عداد مجاني واحد (10 فتحات) بدل ثلاثة عدادات
        // منفصلة. ENTRY لأن الشاشة المدمجة مركز تصفّح (مراجعة
        // وسجل وبطاقات)، فالفتح نفسه هو الاستخدام المكتمل؛ عدّادا
        // الإتمام القديمين (جلسة Anki / جلسة بنك) أُلغيا مع الدمج.
        ToolDef("my_mistakes", "أخطائي", ToolUsageKind.ENTRY, "فتح «أخطائي» (المراجعة المتباعدة أو سجل الاختبارات أو بطاقات Anki — الاطلاع هو الاستخدام)"),
        // 1.2.82 (إصلاح دمج): هاتان الأداتان أُزيلتا خطأً مع
        // دمج الأخطاء — ليستا من الأدوات الثلاث المدمجة،
        // وما زالتا مدخلَي أدوات حيّين (ToolsScreen + الدرج)،
        // فإزالتهما من السجل كانت تفتحهما دون بوابة.
        // أُعيدتا كما كانتا تمامًا (20 − 3 + 1 = 18 أداة).
        ToolDef("study_guide", "دليل الدراسة", ToolUsageKind.ENTRY, "فتح الدليل (الاطلاع هو الاستخدام)"),
        ToolDef("study_planner", "مخطط جدول الدراسة", ToolUsageKind.ENTRY, "فتح المخطط (الاطلاع هو الاستخدام)"),
        ToolDef("logbook", "سجلّ حالاتي", ToolUsageKind.COMPLETION, "حفظ قيد حالة جديد واحد"),
        ToolDef("focus_timer", "مؤقت التركيز", ToolUsageKind.COMPLETION, "بدء جلسة تركيز واحدة"),
        // 1.2.83 — the four new server-driven tools (content lives
        // as JSON on the gateway, never hard-coded in the APK).
        // One use = finishing one case to its reveal.
        ToolDef("tool_forensic", "المحقّق الشرعيّ", ToolUsageKind.COMPLETION, "إنهاء قضية شرعية واحدة حتى كشفها"),
        ToolDef("tool_outbreak", "محقّق الأوبئة", ToolUsageKind.COMPLETION, "إنهاء قضية وبائية واحدة حتى كشفها"),
        ToolDef("tool_poison", "كاشف السموم", ToolUsageKind.COMPLETION, "إنهاء حالة سموم واحدة حتى كشفها"),
        // Radiology is FREE FOREVER — never gated, never counted.
        ToolDef("tool_radiology", "اعثر على الآفة", ToolUsageKind.COMPLETION, "إنهاء حالة أشعة واحدة حتى كشفها", freeForever = true),
        // Audio cases: 10 free, then activated — like forensic/
        // outbreak/poison (not free forever like radiology).
        ToolDef("tool_audio_cases", "حالات سريرية صوتية", ToolUsageKind.COMPLETION, "إنهاء حالة صوتية واحدة حتى شرحها"),
        // 1.2.99 — حاسبة المعدل والمفاضلة: محلية بالكامل بلا
        // اتصال (حدود سابقة مدمجة)، كباقي الأدوات 10 مجانية.
        ToolDef("rate_calculator", "حاسبة المعدل والمفاضلة", ToolUsageKind.COMPLETION, "حساب معدل مكتمل واحد يظهر نتيجته")
    )

    /** 1.2.82: the three pre-merge titles still route (drawer,
     * home review-due tile, widget, notification) — they resolve
     * to the merged «أخطائي» tool so every legacy path stays
     * gated by the same single counter instead of slipping
     * through ungated. */
    private val LEGACY_TITLES: Map<String, String> = mapOf(
        // 1.2.86: بند الدرج الظاهر «بطاقات FSRS» — نفس أداة
        // «أخطائي» وعدادها، فلا يفتح البطاقات بلا بوابة.
        "بطاقات FSRS" to "my_mistakes",
        "المراجعة الذكية Anki" to "my_mistakes",
        "المراجعة الذكية Anki - الخاطئة" to "my_mistakes",
        "بنك أخطائي" to "my_mistakes",
        // 1.2.87: البندان المستقلان الجديدان بالدرج — نفس البوابة
        // والعداد، بلا أي جمع بالواجهة أو التنقل.
        "المراجعة المتباعدة" to "my_mistakes",
        "سجل الاختبارات" to "my_mistakes",
        "سجل أخطائي والاختبارات" to "my_mistakes"
    )

    fun byTitle(title: String): ToolDef? =
        TOOLS.firstOrNull { it.title == title }
            ?: LEGACY_TITLES[title]?.let { byId(it) }
    fun byId(id: String): ToolDef? = TOOLS.firstOrNull { it.id == id }

    enum class Access { ALLOW, LOCKED }

    data class Decision(val access: Access, val remainingFree: Int)

    /** Pure gate decision. Activated always passes (offline-safe). */
    fun decide(usedCount: Int, freeLimit: Int, activated: Boolean): Decision {
        if (activated) return Decision(Access.ALLOW, Int.MAX_VALUE)
        val remaining = (freeLimit - usedCount).coerceAtLeast(0)
        return Decision(if (remaining > 0) Access.ALLOW else Access.LOCKED, remaining)
    }

    /** 1.2.83: the [ToolDef]-aware decision — a free-forever tool is never locked. */
    fun decideFor(def: ToolDef, usedCount: Int, freeLimit: Int, activated: Boolean): Decision {
        if (def.freeForever) return Decision(Access.ALLOW, Int.MAX_VALUE)
        return decide(usedCount, freeLimit, activated)
    }
}
