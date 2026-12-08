package sy.medpro.watani.ui.widget

import sy.medpro.watani.R

/**
 * مكتبة خلفيات ويدجت v3: صور معالم سورية معالجة (قصّ مربع
 * مركّز على المعلم) كموارد drawable — تُضبط بمرجعها في
 * RemoteViews فلا تكلّف الـBinder شيئًا عند أي تحديث. الترتيب
 * هنا هو ترتيب التدوير اليومي الحتمي.
 *
 * 1.2.70 Z4: كل الصور الآن WebP بحدّ 720px (مقاس العرض الفعلي
 * للويدجت بعد القصّ المركزي — الـBitmap نفسه مسقوف عند 1200px
 * ويُقصّ منه شريط بنسبة الويدجت) بدل JPG/WebP بحدّ 1200px:
 * المجموعة كلها 4.6MB ← 2.5MB بلا أي تغيير بالمراجع (اسم المورد
 * لا يحمل الامتداد).
 *
 * المصادر والتراخيص موثّقة في
 * ~/workspace/widget-v3-mockups/src/SOURCES.txt وفي سجل
 * البناء WIDGET_V3.md.
 *
 * ⛔ قاعدة الدكتور (16 نوفمبر 14:43، بعد تجربة الجهاز): لا
 * معالم دينية في التدوير أبدًا — لا جامع ولا كنيسة ولا دير؛
 * تراث سوري غير ديني فقط (قلاع، آثار، أسواق وخانات، بيوت
 * قديمة، طبيعة). الاستثناء الوحيد بأمر الدكتور نفسه
 * (7 كانون الأول 2026، «اضيفه»): الجامع الأموي — دمشق.
 * اختبار وحدة في WidgetV3LogicTest يحرس القاعدة
 * والاستثناء معًا.
 */
internal data class Landmark(val name: String, val drawableRes: Int)

internal object LandmarkLibrary {

    val all: List<Landmark> = listOf(
        Landmark("خان أسعد باشا — دمشق", R.drawable.widget_bg_khan_asad_pasha),
        Landmark("قلعة حلب", R.drawable.widget_bg_aleppo),
        Landmark("تدمر", R.drawable.widget_bg_palmyra),
        Landmark("نواعير حماة", R.drawable.widget_bg_hama),
        Landmark("قلعة الحصن", R.drawable.widget_bg_krak),
        Landmark("مدرج بصرى", R.drawable.widget_bg_bosra),
        Landmark("دمشق من جبل قاسيون", R.drawable.widget_bg_damascus_qasioun),
        Landmark("قصر العظم — دمشق", R.drawable.widget_bg_azem_palace),
        Landmark("سوق الحميدية — دمشق", R.drawable.widget_bg_hamidiyeh_souk),
        Landmark("باب توما — دمشق القديمة", R.drawable.widget_bg_bab_touma),
        Landmark("قلعة دمشق", R.drawable.widget_bg_damascus_citadel),
        Landmark("أفاميا", R.drawable.widget_bg_apamea),
        Landmark("معلولا", R.drawable.widget_bg_maaloula),
        Landmark("مكتب عنبر — دمشق القديمة", R.drawable.widget_bg_maktab_anbar),
        Landmark("قلعة جعبر", R.drawable.widget_bg_jabar_castle),
        Landmark("قلعة المرقب", R.drawable.widget_bg_margat),
        Landmark("قلعة صلاح الدين", R.drawable.widget_bg_saladin_castle),
        Landmark("جزيرة أرواد", R.drawable.widget_bg_arwad),
        Landmark("أوغاريت — رأس شمرا", R.drawable.widget_bg_ugarit),
        Landmark("الجسر المعلق — دير الزور", R.drawable.widget_bg_deir_ezzor_bridge),
        Landmark("أسواق حلب القديمة", R.drawable.widget_bg_aleppo_souk),
        Landmark("قلعة الرحبة — الفرات", R.drawable.widget_bg_rahba_castle),
        Landmark("سرجيلا — المدن المنسية", R.drawable.widget_bg_serjilla),
        Landmark("دورا أوروبوس", R.drawable.widget_bg_dura_europos),
        Landmark("البيمارستان النوري — دمشق", R.drawable.widget_bg_bimaristan_nuri),
        Landmark("قلعة شيزر", R.drawable.widget_bg_shaizar),
        Landmark("قلعة مصياف", R.drawable.widget_bg_masyaf),
        Landmark("محطة الحجاز — دمشق", R.drawable.widget_bg_hejaz_station),
        Landmark("كسب — الجبل والبحر", R.drawable.widget_bg_kessab),
        Landmark("برج صافيتا", R.drawable.widget_bg_safita),
        // الاستثناء الوحيد بأمر الدكتور نفسه (7 كانون الأول 2026،
        // «اضيفه»): الجامع الأموي — أيقونة دمشق الأشهر، والمعلم
        // السوري الأبرز الغائب عن المجموعة.
        Landmark("الجامع الأموي — دمشق", R.drawable.widget_bg_umayyad_mosque)
    )
}
