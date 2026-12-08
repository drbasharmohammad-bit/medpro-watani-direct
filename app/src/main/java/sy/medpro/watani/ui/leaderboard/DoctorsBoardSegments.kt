package sy.medpro.watani.ui.leaderboard

/**
 * مقاطع شريط التقسيم الوردي/الأزرق: كل مقطع (أنثى؟، وزن).
 * الجانب الصفري يُسقَط — Compose يرمي IllegalArgumentException
 * على weight(0)، فأسبوعٌ بفريق واحد (0/100) كان يُسقط التطبيق
 * لحظة وصول البيانات (بلاغ المالك 2026-12-08 04:20 EST).
 * القائمة الفارغة مستحيلة (المجموع 100 دائمًا) لكنها تُعاد
 * 50/50 دفاعيًا. النسبتان المعروضتان تحت الشريط تبقيان كما
 * أرسلهما الخادم تمامًا (0% / 100%).
 *
 * ملف مستقل (بناء 1.2.78): كان في DoctorsBoardLogic.kt فصار
 * عدد دوال ذلك الملف 11 وتجاوز حد detekt (10)، فنُقل إلى هنا
 * دون أي تغيير في السلوك.
 */
fun splitBarSegments(femaleShare: Int, maleShare: Int): List<Pair<Boolean, Float>> {
    val segments = listOf(true to femaleShare.toFloat(), false to maleShare.toFloat())
        .filter { it.second > 0 }
    if (segments.isNotEmpty()) return segments
    val equalWeight = (PERCENT_TOTAL / 2).toFloat()
    return listOf(true to equalWeight, false to equalWeight)
}
