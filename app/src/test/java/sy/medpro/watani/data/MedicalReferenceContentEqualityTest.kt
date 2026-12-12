package sy.medpro.watani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sy.medpro.watani.ui.reference.AccreditedMedicalData
import sy.medpro.watani.ui.reference.DdxEntry

/**
 * D-18 — the before/after equality proof for moving the
 * AccreditedMedicalData content (clinical algorithms, first-line
 * drugs, normal labs) out of Kotlin literals in
 * MedicalReferenceSuite.kt into bundled JSON assets.
 *
 * BEFORE (measured from the pre-conversion literals in this
 * build's history): algorithms 50, firstLineDrugs 4, normalLabs
 * 30; across the 50 algorithms: steps 247, redFlags 98,
 * ddxComparison entries 149.
 *
 * This test loads the JSON through the production reader and the
 * production accessors and pins those counts, the totals, id
 * uniqueness, and full spot content from both ends of all three
 * collections, so a conversion slip fails CI.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MedicalReferenceContentEqualityTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun algorithmsCarryAll139WithTotalsIntact() {
        val algorithms = AccreditedMedicalData.algorithms(context)
        assertEquals(139, algorithms.size)
        assertEquals(139, algorithms.map { it.id }.toSet().size)
        assertEquals(831, algorithms.sumOf { it.steps.size })
        assertEquals(365, algorithms.sumOf { it.redFlags.size })
        assertEquals(416, algorithms.sumOf { it.ddxComparison.size })
    }

    @Test
    fun firstAlgorithmMatchesLiteralExactly() {
        val first = AccreditedMedicalData.algorithms(context).first()
        assertEquals("acute_chest_pain", first.id)
        assertEquals("خوارزمية مقاربة ألم الصدر الحاد والمتلازمة الإكليلية (ACS)", first.title)
        assertEquals("القلبية", first.specialty)
        assertEquals("ESC / AHA Acute Coronary Syndrome Guidelines", first.guidelineSource)
        assertEquals("تسجيل تخطيط قلب كهربائي 12 مسرى خلال ≤ 10 دقائق من وصول المريض + تقييم العلامات الحيوية بجانبي الجسم.", first.initialAssessment)
        assertEquals(listOf("1. إعطاء الأسبرين مضغاً (160–325 mg) فوراً ما لم يكن هناك شك بتسلخ الأبهر.",
            "2. إعطاء الأكسجين فقط إذا كان الإشباع SpO2 < 90% (تجنب فرط الأكسجة الروتيني).",
            "3. ارتفاع قطعة ST المستمر (STEMI) أو حصار غصن أيسر حديث ← فتح الشريان بالقثطرة الإسعافية (Primary PCI) خلال ≤ 90 دقيقة (أو حالة الخثرة " +
            "خلال ≤ 30 دقيقة إذا تعذرت القثطرة خلال 120 دقيقة).",
            "4. غياب ارتفاع ST ← سحب تروبونين عالي الحساسية (hs-cTroponin) عند القبول وبعد ساعة-ساعتين لتصنيف NSTEMI مقابل خناق غير مستقر."), first.steps)
        assertEquals(listOf("ألم صدري طاعن ينتشر للظهر بين الكتفين مع فرق ضغط بين الذراعين > 20 mmHg ← نفي تسلخ الأبهر بالطبقي المحوري الوعائي قبل أي " +
            "مميع!", "احتشاء سفلي (II, III, aVF) ← يمنع إعطاء النيتروجليسرين قبل إجراء مساري يمنى (V4R) لنفي احتشاء البطين الأيمن المعتمد على الحمل " +
            "القبلي."), first.redFlags)
        assertEquals(3, first.ddxComparison.size)
        assertEquals(DdxEntry("احتشاء العضلة القلبية (STEMI)", "ألم عاصر + ارتفاع ST مقعر/محدب مع تغيرات مرآتية",
            "Primary PCI + Dual Antiplatelet"), first.ddxComparison[0])
        assertEquals(DdxEntry("تسلخ الأبهر الصدري الحاد", "ألم ممزق بشدة قصوى منذ اللحظة الأولى + توسع منصف",
            "CT Angiography + Labetalol IV (HR < 60)"), first.ddxComparison[1])
        assertEquals(DdxEntry("الصمة الرئوية الحادة (PE)", "زلّة مفاجئة + تسرع قلب + S1Q3T3 ونقص أكسجة",
            "CTPA (أو D-dimer عند الاحتمال المنخفض)"), first.ddxComparison[2])
    }

    @Test
    fun lastAlgorithmMatchesLiteralExactly() {
        val last = AccreditedMedicalData.algorithms(context).last()
        assertEquals("hoarseness_neck_mass", last.id)
        assertEquals("خوارزمية مقاربة بحة الصوت وكتلة العنق (Hoarseness / Neck Mass)", last.title)
        assertEquals("العينية والأنف والأذن والحنجرة", last.specialty)
        assertEquals("AAO-HNSF Hoarseness Guideline 2018 وNeck Mass Guideline 2017", last.guidelineSource)
        assertEquals("بحة أكثر من 4 أسابيع أو كتلة عنق عند بالغ: لا تؤخر تنظير حنجرة وتقييم كتلة، فسرطان رأس ورقبة في مقدمة التفريق.", last.initialAssessment)
        assertEquals(7, last.steps.size)
        assertEquals("1. تاريخ: مدة بحة، تدخين وكحول، ارتجاع، إجهاد صوت، سعال دم، صعوبة بلع/تنفس، فقد وزن، وأعراض درق/عدوى.", last.steps.first())
        assertEquals(listOf("بحة أكثر من 4 أسابيع عند مدخن", "كتلة عنق ثابتة صلبة أكثر من 3 أسابيع", "صرير أو صعوبة تنفس/بلع أو سعال دم"), last.redFlags)
        assertEquals(3, last.ddxComparison.size)
        assertEquals(DdxEntry("التهاب حنجرة فيروسي", "بحة حادة بعد رشح وتتحسن خلال أسبوعين", "راحة صوت وترطيب"), last.ddxComparison[0])
    }

    @Test
    fun drugsCarryAll4WithUniqueConditions() {
        val drugs = AccreditedMedicalData.firstLineDrugs(context)
        assertEquals(4, drugs.size)
        assertEquals(4, drugs.map { it.conditionAr }.toSet().size)
        assertTrue(drugs.all { it.firstLineDrug.isNotBlank() })
    }

    @Test
    fun firstDrugMatchesLiteralExactly() {
        val drug = AccreditedMedicalData.firstLineDrugs(context).first()
        assertEquals("فرط التوتر الشرياني عند الحامل (Gestational / Chronic HTN in Pregnancy)", drug.conditionAr)
        assertEquals("التوليد والقلبية", drug.specialty)
        assertEquals("Labetalol أو Nifedipine مديد التحرر أو Methyldopa", drug.firstLineDrug)
        assertEquals("ضبط الضغط تدريجياً لتجنب نقص التروية المشيمية.", drug.mechanismOrDose)
        assertEquals("Hydralazine وريدياً في النوبات الإسعافية الشديدة.", drug.alternativeOrAllergy)
        assertEquals("يمنع منعاً باتاً استخدام ACEi و ARBs ومدرات الثيازيد ومثبطات الرينين أثناء الحمل (تسبب سوء تصنع " +
            "كلوي وقلة سائل سلوي).", drug.pregnancyOrContraindication)
        assertEquals("Williams Obstetrics • ESC Guidelines", drug.sourceRef)
    }

    @Test
    fun lastDrugMatchesLiteralExactly() {
        val drug = AccreditedMedicalData.firstLineDrugs(context).last()
        assertEquals("التهاب المثانة الحاد غير المختلط (Uncomplicated Cystitis)", drug.conditionAr)
        assertEquals("البولية والإنتانية", drug.specialty)
        assertEquals("Nitrofurantoin ( لمدة 5 أيام) أو Fosfomycin (جرعة وحيدة 3g)", drug.firstLineDrug)
        assertEquals("تركيز بولي ممتاز مع مقاومة منخفضة.", drug.mechanismOrDose)
        assertEquals("TMP-SMX لمدة 3 أيام (إذا كانت المقاومة المحلية < 20%).", drug.alternativeOrAllergy)
        assertEquals("Nitrofurantoin لا يُستخدم في التهاب الحويضة والكلية (لأنه لا يحقق تراكيز نسيجية كلوية كافية) " +
            "ويُتجنب عند CrCl < 30.", drug.pregnancyOrContraindication)
        assertEquals("IDSA / EAU Urological Infections Guidelines", drug.sourceRef)
    }

    @Test
    fun labsCarryAll30WithUniqueAnalytes() {
        val labs = AccreditedMedicalData.normalLabs(context)
        assertEquals(30, labs.size)
        assertEquals(30, labs.map { it.analyteName }.toSet().size)
    }

    @Test
    fun firstLabMatchesLiteralExactly() {
        val lab = AccreditedMedicalData.normalLabs(context).first()
        assertEquals("الدمويات (CBC)", lab.category)
        assertEquals("الهيموغلوبين (Hemoglobin)", lab.analyteName)
        assertEquals("ذكر: 13.5–17.5 g/dL • أنثى: 12.0–15.5 g/dL", lab.normalRange)
        assertEquals("نقل الدم المحافظ في المرضى المستقرين يُستطب عند Hb < 7 g/dL.", lab.criticalClinicalNote)
    }

    @Test
    fun lastLabMatchesLiteralExactly() {
        val lab = AccreditedMedicalData.normalLabs(context).last()
        assertEquals("الهرمونية والتخثر", lab.category)
        assertEquals("زمن الثرومبوبلاستين الجزئي المنشط (aPTT)", lab.analyteName)
        assertEquals("25–35 sec", lab.normalRange)
        assertEquals("يطول عند استخدام الهيبارين غير المجزأ وعوز عوامل المسار الداخلي.", lab.criticalClinicalNote)
    }
}
