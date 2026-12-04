package sy.medpro.watani.ui.clinical

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Integrated compute layer for the descriptive calc specs (set1/set2).
// Computes only the closed-form arithmetic specs from set1.kt / set2.kt.
// Every formula below is the one named in its spec's formula string, and
// every branch was verified against that spec's own workedExample
// (see the task report). Point-based clinical scores have no arithmetic
// compute: they need a score UI, not this layer.
// No Android imports, no side effects.
//
// عقد النتيجة: evaluateCalcSpec هي نقطة الحساب الوحيدة. النجاح Value بنص
// جاهز للعرض، والفشل Rejected بسبب عربي واضح يظهر للمستخدم — لا فراغ صامت.
// computeCalcSpec غلاف توافق قديم: Value ← النص، Rejected ← null.
//
// قاعدة التصنيف والعرض الموحّدة (ملزمة لكل فرع له تصنيف band وقيمة معروضة):
// التصنيف يُشتق من القيمة المقرّبة بنفس دقة العرض، لا من القيمة الخام.
// أي: rv = roundTo(القيمة الخام، عدد أرقام العرض)، والـband يُشتق من rv،
// والمعروض هو fmt(rv). بهذا لا يعرض التطبيق «12» مصنّفة «مرتفعة» أبداً.

sealed interface CalcOutcome {
    data class Value(val text: String) : CalcOutcome
    data class Rejected(val reason: String) : CalcOutcome
}

private fun fmt(v: Double, digits: Int): String =
    String.format(java.util.Locale.US, "%.${digits}f", v)

// Rounds to the given number of decimal digits (same precision fmt shows)
// and normalizes -0.0 to 0.0. Uses HALF_UP (away from zero at .5) so the
// result always matches what String.format in fmt() prints — Kotlin's
// roundToInt ties toward +infinity instead, which disagreed with fmt on
// exact negative halves (e.g. -12.5 displayed -13 but rounded to -12).
// floor/abs also avoids roundToInt's Int saturation on huge values.
private fun roundTo(v: Double, digits: Int): Double {
    val factor = ROUNDING_POWER_BASE.pow(digits)
    val scaled = v * factor
    val magnitude = kotlin.math.floor(kotlin.math.abs(scaled) + ROUNDING_HALF)
    val r = (if (scaled < 0) -magnitude else magnitude) / factor
    return if (r == 0.0) 0.0 else r
}

private fun missingInputs(): CalcOutcome =
    CalcOutcome.Rejected("أدخل جميع القيم")

// Wave5-C4: named constants for every calculator (values byte-identical to
// the literals they replaced; grouped per calculator).
private const val ROUNDING_POWER_BASE = 10.0
private const val ROUNDING_HALF = 0.5
private const val FLAG_TRUE_THRESHOLD = 0.5
// CKD-EPI 2021
private const val CKD_EPI_BASE = 142.0
private const val CKD_EPI_KAPPA_FEMALE = 0.7
private const val CKD_EPI_KAPPA_MALE = 0.9
private const val CKD_EPI_ALPHA_FEMALE = -0.241
private const val CKD_EPI_ALPHA_MALE = -0.302
private const val CKD_EPI_EXPONENT = -1.200
private const val CKD_EPI_FEMALE_FACTOR = 1.012
private const val EGFR_G1_MIN = 90.0
private const val EGFR_G2_MIN = 60.0
private const val EGFR_G3A_MIN = 45.0
private const val EGFR_G3B_MIN = 30.0
private const val EGFR_G4_MIN = 15.0
// Albumin corrections / anion gap
private const val ALBUMIN_REFERENCE_G_DL = 4.0
private const val CORRECTED_CA_PER_ALBUMIN = 0.8
private const val CA_LOW_MAX = 8.5
private const val CA_NORMAL_MAX = 10.2
private const val CA_HIGH_MAX = 12.0
private const val AG_REFERENCE = 12.0
private const val AG_LOW_MAX = 8.0
private const val AG_ALBUMIN_FACTOR = 2.5
// Osmolality
private const val GLUCOSE_DIVISOR = 18.0
private const val BUN_DIVISOR = 2.8
private const val OSM_LOW_MAX = 275.0
private const val OSM_NORMAL_MAX = 295.0
private const val OSM_HIGH_MAX = 320.0
private const val OSMOLAR_GAP_NORMAL_MAX = 10.0
// Winter / delta ratio
private const val HCO3_REFERENCE = 24.0
private const val WINTERS_COEF = 1.5
private const val WINTERS_INTERCEPT = 8.0
private const val DELTA_RATIO_COMBINED_MAX = 0.4
private const val DELTA_RATIO_MIXED_MAX = 0.8
// Corrected sodium / fractional excretions
private const val GLUCOSE_REFERENCE_MG_DL = 100.0
private const val NA_CORRECTION_PER_100_GLUCOSE = 1.6
private const val PERCENT_FACTOR = 100.0
private const val FEUREA_PRERENAL_MAX = 35.0
private const val FEUREA_INDETERMINATE_MAX = 50.0
// MELD / MELD-Na
private const val MELD_COEF_BILIRUBIN = 3.78
private const val MELD_COEF_INR = 11.2
private const val MELD_COEF_CREATININE = 9.57
private const val MELD_INTERCEPT = 6.43
private const val MELD_DIALYSIS_CREATININE = 4.0
private const val MELD_CREATININE_CLAMP_MAX = 4.0
private const val MELD_SCORE_MIN = 6
private const val MELD_SCORE_MAX = 40
private const val MELD_SCORE_MIN_D = 6.0
private const val MELD_SCORE_MAX_D = 40.0
private const val MELD_BAND_1_MAX = 10
private const val MELD_BAND_2_MAX = 19
private const val MELD_BAND_3_MAX = 29
private const val MELD_BAND_4_MAX = 39
private const val MELD_FLOOR_TRIGGER = 11.0
private const val MELD_NA_NA_CLAMP_MIN = 125.0
private const val MELD_NA_NA_CLAMP_MAX = 137.0
private const val MELD_NA_COEF_NA_GAP = 1.32
private const val MELD_NA_INTERACTION_COEF = 0.033
// FIB-4 / APRI
private const val FIB4_LOW_MAX = 1.30
private const val FIB4_HIGH_MIN = 2.67
private const val APRI_SIGNIFICANT_MIN = 1.5
private const val APRI_INDETERMINATE_MIN = 0.5
// QTc / MAP / BMI / BSA
private const val QTC_DANGER_MIN = 500.0
private const val QTC_PROLONGED_MIN = 470.0
private const val QTC_BORDERLINE_MIN = 450.0
private const val QTC_FRIDERICIA_CUBE_ROOT_DENOMINATOR = 3.0
private const val MAP_PULSE_PRESSURE_DIVISOR = 3.0
private const val MAP_LOW_MIN = 65.0
private const val MAP_NORMAL_MIN = 70.0
private const val MAP_NORMAL_MAX = 110.0
private const val BMI_UNDERWEIGHT_MAX = 18.5
private const val BMI_NORMAL_MAX = 25.0
private const val BMI_OVERWEIGHT_MAX = 30.0
private const val BMI_OBESE_2_MIN = 35.0
private const val BMI_OBESE_3_MIN = 40.0
private const val MOSTELLER_DIVISOR = 3600.0
// IBW / adjusted weight
private const val CM_PER_INCH = 2.54
private const val IBW_FEMALE_BASE_KG = 45.5
private const val IBW_MALE_BASE_KG = 50.0
private const val IBW_PER_INCH_KG = 2.3
private const val IBW_REFERENCE_HEIGHT_IN = 60.0
private const val ADJUSTED_BW_FACTOR = 0.4
// Ca x Phos / free water / sodium correction limits
private const val CA_PHOS_GOAL_MAX = 55.0
private const val CA_PHOS_TARGET_MAX = 70.0
private const val NA_REFERENCE_MEQ_L = 140.0
private const val NA_CORRECTION_CONSERVATIVE_24H = 8.0
private const val NA_CORRECTION_ABSOLUTE_24H = 10.0
private const val NA_CORRECTION_48H = 18.0
// TSAT / HOMA / LDL
private const val TSAT_LOW_MAX = 20.0
private const val TSAT_NORMAL_MAX = 50.0
private const val HOMA_DIVISOR = 405.0
private const val HOMA_GRAY_ZONE_MAX = 2.5
private const val FRIEDEWALD_TG_LIMIT = 400.0
private const val TG_DIVISOR = 5.0
private const val LDL_OPTIMAL_MAX = 100.0
private const val LDL_NEAR_OPTIMAL_MAX = 130.0
private const val LDL_BORDERLINE_MAX = 160.0
private const val LDL_HIGH_MAX = 190.0
// Oxygenation
private const val PF_NORMAL_MIN = 300.0
private const val PF_MILD_MAX = 200.0
private const val PF_SEVERE_MAX = 100.0
private const val ALVEOLAR_PRESSURE_FACTOR = 713.0
private const val RESPIRATORY_QUOTIENT = 0.8
private const val EXPECTED_AA_AGE_DIVISOR = 4.0
private const val EXPECTED_AA_INTERCEPT = 4.0
private const val OI_MILD_MAX = 10.0
private const val OI_MODERATE_MAX = 20.0
private const val OI_ECMO_THRESHOLD = 40.0
// Maintenance fluids (4-2-1) / blood volume / shock index
private const val FIRST_TIER_WEIGHT_LIMIT_KG = 10.0
private const val SECOND_TIER_WEIGHT_SPAN_KG = 10.0
private const val SECOND_TIER_WEIGHT_LIMIT_KG = 20.0
private const val ML_PER_KG_FIRST_TIER = 100.0
private const val ML_PER_KG_SECOND_TIER = 50.0
private const val ML_PER_KG_REST_TIER = 20.0
private const val HOURS_PER_DAY_D = 24.0
private const val ML_PER_LITER = 1000.0
private const val SHOCK_INDEX_NORMAL_MAX = 0.7
private const val SHOCK_INDEX_BORDERLINE_MAX = 0.9

fun evaluateCalcSpec(specId: String, inputs: Map<String, Double>): CalcOutcome {
    // Any non-finite entered value invalidates the whole computation.
    if (inputs.values.any { !it.isFinite() }) {
        return CalcOutcome.Rejected("قيمة غير صالحة (NaN أو ما لا نهاية)")
    }
    // The 19 point-based clinical scores (child_pugh, qsofa,
    // sirs_criteria, sofa_score, nihss, spesi_simplified, perc_rule,
    // hasbled, padua_vte, timi_ua_nstemi, ranson_pancreatitis,
    // bisap_pancreatitis, glasgow_blatchford, rockall_bleeding,
    // alvarado_appendicitis, air_appendicitis, centor_modified,
    // mews_score, news2_score) are no longer descriptive-only: they are
    // computed by the dedicated score engine in scoreCompute.kt, and the
    // UI routes them to evaluateScoreSpec with per-item option
    // selections, never to this numeric layer. Reaching evaluateCalcSpec
    // with one of them (or with any unknown id) is therefore an error,
    // rejected explicitly below instead of returning a silent blank.
    return CalcRenalSpecs.eval(specId, inputs)
        ?: CalcLiverCardioSpecs.eval(specId, inputs)
        ?: CalcBodySpecs.eval(specId, inputs)
        ?: CalcMetabolicSpecs.eval(specId, inputs)
        ?: CalcCriticalSpecs.eval(specId, inputs)
        ?: CalcOutcome.Rejected("هذه الحاسبة وصفية بلا حساب")
}

private object CalcRenalSpecs {
    fun eval(specId: String, inputs: Map<String, Double>): CalcOutcome? {
        return when (specId) {
            "egfr_ckd_epi_2021" -> calcEgfrCkdEpi2021(inputs)
            "corrected_calcium" -> calcCorrectedCalcium(inputs)
            "anion_gap" -> calcAnionGap(inputs)
            "anion_gap_albumin_corrected" -> calcAnionGapAlbuminCorrected(inputs)
            "serum_osmolality" -> calcSerumOsmolality(inputs)
            "osmolar_gap" -> calcOsmolarGap(inputs)
            "winters_formula" -> calcWintersFormula(inputs)
            "delta_ratio" -> calcDeltaRatio(inputs)
            "corrected_sodium_hyperglycemia" -> calcCorrectedSodiumHyperglycemia(inputs)
            else -> null
        }
    }

    private fun calcEgfrCkdEpi2021(inputs: Map<String, Double>): CalcOutcome {
        val scr = inputs["scr"]
        val age = inputs["age"]
        val femaleRaw = inputs["female"]
        return when {
            scr == null || age == null || femaleRaw == null -> missingInputs()
            scr != null && scr <= 0.0 -> CalcOutcome.Rejected("الكرياتينين يجب أن يكون أكبر من صفر لحساب eGFR")
            else -> {
                val female = femaleRaw >= FLAG_TRUE_THRESHOLD
                val kappa = if (female) CKD_EPI_KAPPA_FEMALE else CKD_EPI_KAPPA_MALE
                val alpha = if (female) CKD_EPI_ALPHA_FEMALE else CKD_EPI_ALPHA_MALE
                val ratio = scr / kappa
                var v = CKD_EPI_BASE * minOf(ratio, 1.0).pow(alpha) *
                    maxOf(ratio, 1.0).pow(CKD_EPI_EXPONENT) *
                    0.9938.pow(age)
                if (female) v *= CKD_EPI_FEMALE_FACTOR
                val rv = roundTo(v, 1)
                val band = when {
                    rv >= EGFR_G1_MIN -> "G1 (طبيعي أو مرتفع)"
                    rv >= EGFR_G2_MIN -> "G2 (انخفاض خفيف)"
                    rv >= EGFR_G3A_MIN -> "G3a (انخفاض خفيف إلى متوسط)"
                    rv >= EGFR_G3B_MIN -> "G3b (انخفاض متوسط إلى شديد)"
                    rv >= EGFR_G4_MIN -> "G4 (انخفاض شديد)"
                    else -> "G5 (فشل كلوي)"
                }
                CalcOutcome.Value("eGFR = ${fmt(rv, 1)} mL/min/1.73 m² — $band")
            }
        }
    }

    private fun calcCorrectedCalcium(inputs: Map<String, Double>): CalcOutcome {
        val ca = inputs["ca"]
        val albumin = inputs["albumin"]
        return when {
            ca == null || albumin == null -> missingInputs()
            albumin != null && albumin >= ALBUMIN_REFERENCE_G_DL -> CalcOutcome.Rejected(
                    "الألبومين طبيعي أو مرتفع (≥ 4.0 g/dL): معادلة التصحيح غير صالحة هنا — قس الكالسيوم المتأين"
                )
            else -> {
                val v = ca + CORRECTED_CA_PER_ALBUMIN * (ALBUMIN_REFERENCE_G_DL - albumin)
                val rv = roundTo(v, 1)
                val band = when {
                    rv < CA_LOW_MAX -> "نقص كلس الدم"
                    rv <= CA_NORMAL_MAX -> "طبيعي"
                    rv <= CA_HIGH_MAX -> "فرط كلس الدم"
                    else -> "فرط كلس شديد يستدعي تقييماً عاجلاً"
                }
                CalcOutcome.Value("الكالسيوم المصحح = ${fmt(rv, 1)} mg/dL — $band")
            }
        }
    }

    private fun calcAnionGap(inputs: Map<String, Double>): CalcOutcome {
        val na = inputs["na"]
        val cl = inputs["cl"]
        val hco3 = inputs["hco3"]
        return when {
            na == null || cl == null || hco3 == null -> missingInputs()
            else -> {
                val v = na - (cl + hco3)
                val rv = roundTo(v, 0)
                val band = when {
                    rv < AG_LOW_MAX -> "أقل من المرجع"
                    rv <= AG_REFERENCE -> "طبيعية"
                    else -> "مرتفعة (حماض استقلابي مرتفع الفجوة)"
                }
                CalcOutcome.Value("الفجوة الأنيونية = ${fmt(rv, 0)} mEq/L — $band")
            }
        }
    }

    private fun calcAnionGapAlbuminCorrected(inputs: Map<String, Double>): CalcOutcome {
        val ag = inputs["ag"]
        val albumin = inputs["albumin"]
        return when {
            ag == null || albumin == null -> missingInputs()
            albumin != null && albumin >= ALBUMIN_REFERENCE_G_DL -> CalcOutcome.Rejected(
                    "الألبومين طبيعي أو مرتفع (≥ 4.0 g/dL): التصحيح بالألبومين يطبق عند نقص الألبومين فقط"
                )
            else -> {
                val v = ag + AG_ALBUMIN_FACTOR * (ALBUMIN_REFERENCE_G_DL - albumin)
                val rv = roundTo(v, 1)
                val band = when {
                    rv < AG_LOW_MAX -> "أقل من المرجع"
                    rv <= AG_REFERENCE -> "طبيعية"
                    else -> "مرتفعة (حماض مرتفع الفجوة كان مخفياً بنقص الألبومين)"
                }
                CalcOutcome.Value("الفجوة المصححة = ${fmt(rv, 1)} mEq/L — $band")
            }
        }
    }

    private fun calcSerumOsmolality(inputs: Map<String, Double>): CalcOutcome {
        val na = inputs["na"]
        val glucose = inputs["glucose"]
        val bun = inputs["bun"]
        return when {
            na == null || glucose == null || bun == null -> missingInputs()
            else -> {
                val v = 2.0 * na + glucose / GLUCOSE_DIVISOR + bun / BUN_DIVISOR
                val rv = roundTo(v, 0)
                val band = when {
                    rv < OSM_LOW_MAX -> "نقص أسمولية"
                    rv <= OSM_NORMAL_MAX -> "طبيعية"
                    rv <= OSM_HIGH_MAX -> "فرط أسمولية"
                    else -> "فرط أسمولية شديد"
                }
                CalcOutcome.Value("الأسمولية المحسوبة = ${fmt(rv, 0)} mOsm/kg — $band")
            }
        }
    }

    private fun calcOsmolarGap(inputs: Map<String, Double>): CalcOutcome {
        val measured = inputs["measured"]
        val calculated = inputs["calculated"]
        return when {
            measured == null || calculated == null -> missingInputs()
            else -> {
                val v = measured - calculated
                val rv = roundTo(v, 0)
                val band = when {
                    rv < OSMOLAR_GAP_NORMAL_MAX -> "طبيعية"
                    rv == OSMOLAR_GAP_NORMAL_MAX -> "عند الحد الأعلى"
                    else -> "مرتفعة (ابحث عن كحول سام)"
                }
                CalcOutcome.Value("فجوة الأسمولية = ${fmt(rv, 0)} mOsm/kg — $band")
            }
        }
    }

    private fun calcWintersFormula(inputs: Map<String, Double>): CalcOutcome {
        val hco3 = inputs["hco3"]
        return when {
            hco3 == null -> missingInputs()
            hco3 != null && hco3 >= HCO3_REFERENCE -> CalcOutcome.Rejected("معادلة وينتر للحماض الاستقلابي فقط؛ البيكربونات ≥ 24 ليست حماضًا")
            else -> {
                val v = WINTERS_COEF * hco3 + WINTERS_INTERCEPT
                CalcOutcome.Value("pCO2 المتوقعة = ${fmt(v, 0)} mmHg (النطاق ${fmt(v - 2.0, 0)}–${fmt(v + 2.0, 0)} mmHg)")
            }
        }
    }

    private fun calcDeltaRatio(inputs: Map<String, Double>): CalcOutcome {
        val ag = inputs["ag"]
        val hco3 = inputs["hco3"]
        return when {
            ag == null || hco3 == null -> missingInputs()
            ag != null && ag <= AG_REFERENCE -> CalcOutcome.Rejected("لا حماض مرتفع الفجوة — الفجوة الأنيونية ≤ 12، فنسبة دلتا لا تُطبق")
            hco3 != null && hco3 >= HCO3_REFERENCE -> CalcOutcome.Rejected("البيكربونات غير منخفض (≥ 24) — نسبة دلتا لا تُطبق")
            else -> {
                val denom = HCO3_REFERENCE - hco3
                if (denom <= 0.0) {
                    CalcOutcome.Rejected("البيكربونات تساوي 24 أو أكثر — مقام نسبة دلتا غير صالح")
                } else {
                    val v = (ag - AG_REFERENCE) / denom
                    val rv = roundTo(v, 2)
                    val band = when {
                        rv < DELTA_RATIO_COMBINED_MAX -> "حماض مرتفع الفجوة + حماض طبيعي الفجوة معاً"
                        rv < DELTA_RATIO_MIXED_MAX -> "مختلط (غالباً مرتفع الفجوة + طبيعي الفجوة)"
                        rv <= 2.0 -> "حماض مرتفع الفجوة نقي"
                        else -> "حماض مرتفع الفجوة + قلاء استقلابي"
                    }
                    CalcOutcome.Value("نسبة دلتا = ${fmt(rv, 2)} — $band")
                }
            }
        }
    }

    private fun calcCorrectedSodiumHyperglycemia(inputs: Map<String, Double>): CalcOutcome {
        val na = inputs["na"]
        val glucose = inputs["glucose"]
        return when {
            na == null || glucose == null -> missingInputs()
            glucose != null && glucose <= GLUCOSE_REFERENCE_MG_DL -> CalcOutcome.Rejected("التصحيح يطبق عند فرط سكر الدم فقط (غلوكوز > 100 mg/dL)")
            else -> {
                val v = na + NA_CORRECTION_PER_100_GLUCOSE * (glucose - GLUCOSE_REFERENCE_MG_DL) / GLUCOSE_REFERENCE_MG_DL
                CalcOutcome.Value("الصوديوم المصحح = ${fmt(v, 1)} mEq/L — قارنه بمرجع مختبرك؛ إن كان طبيعياً فالانخفاض المقاس كاذب غالباً")
            }
        }
    }

}
private object CalcLiverCardioSpecs {
    fun eval(specId: String, inputs: Map<String, Double>): CalcOutcome? {
        return when (specId) {
            "fena" -> calcFena(inputs)
            "feurea" -> calcFeurea(inputs)
            "meld" -> calcMeld(inputs)
            "meld_na" -> calcMeldNa(inputs)
            "fib4" -> calcFib4(inputs)
            "apri" -> calcApri(inputs)
            "qtc_bazett" -> calcQtcBazett(inputs)
            "qtc_fridericia" -> calcQtcFridericia(inputs)
            "map" -> calcMap(inputs)
            else -> null
        }
    }

    private fun calcFena(inputs: Map<String, Double>): CalcOutcome {
        val una = inputs["una"]
        val pcr = inputs["pcr"]
        val pna = inputs["pna"]
        val ucr = inputs["ucr"]
        return when {
            una == null || pcr == null || pna == null || ucr == null -> missingInputs()
            pcr != null && pcr <= 0.0 -> CalcOutcome.Rejected("كرياتينين المصل يجب أن يكون أكبر من صفر")
            pna != null && pna <= 0.0 -> CalcOutcome.Rejected("صوديوم المصل يجب أن يكون أكبر من صفر")
            ucr != null && ucr <= 0.0 -> CalcOutcome.Rejected("كرياتينين البول يجب أن يكون أكبر من صفر")
            else -> {
                val v = (una * pcr) / (pna * ucr) * PERCENT_FACTOR
                val rv = roundTo(v, 2)
                val band = when {
                    rv < 1.0 -> "قبل كلوي"
                    rv <= 2.0 -> "غير حاسم"
                    else -> "نخر أنبوبي حاد غالباً"
                }
                CalcOutcome.Value("FENa = ${fmt(rv, 2)}% — $band")
            }
        }
    }

    private fun calcFeurea(inputs: Map<String, Double>): CalcOutcome {
        val uurea = inputs["uurea"]
        val pcr = inputs["pcr"]
        val purea = inputs["purea"]
        val ucr = inputs["ucr"]
        return when {
            uurea == null || pcr == null || purea == null || ucr == null -> missingInputs()
            pcr != null && pcr <= 0.0 -> CalcOutcome.Rejected("كرياتينين المصل يجب أن يكون أكبر من صفر")
            purea != null && purea <= 0.0 -> CalcOutcome.Rejected("يوريا المصل يجب أن تكون أكبر من صفر")
            ucr != null && ucr <= 0.0 -> CalcOutcome.Rejected("كرياتينين البول يجب أن يكون أكبر من صفر")
            else -> {
                val v = (uurea * pcr) / (purea * ucr) * PERCENT_FACTOR
                val rv = roundTo(v, 0)
                val band = when {
                    rv < FEUREA_PRERENAL_MAX -> "قبل كلوي"
                    rv <= FEUREA_INDETERMINATE_MAX -> "غير حاسم"
                    else -> "نخر أنبوبي حاد غالباً"
                }
                CalcOutcome.Value("FEUrea = ${fmt(rv, 0)}% — $band")
            }
        }
    }

    private fun calcMeld(inputs: Map<String, Double>): CalcOutcome {
        val bili = inputs["bilirubin"]
        val inr = inputs["inr"]
        val creat = inputs["creatinine"]
        val dialysisRaw = inputs["dialysis"]
        return when {
            bili == null || inr == null || creat == null || dialysisRaw == null -> missingInputs()
            bili != null && bili <= 0.0 -> CalcOutcome.Rejected("البيليروبين يجب أن يكون أكبر من صفر (تُستخدم قيمته في لوغاريتم)")
            inr != null && inr <= 0.0 -> CalcOutcome.Rejected("INR يجب أن يكون أكبر من صفر (تُستخدم قيمته في لوغاريتم)")
            creat != null && creat <= 0.0 -> CalcOutcome.Rejected("الكرياتينين يجب أن يكون أكبر من صفر (تُستخدم قيمته في لوغاريتم)")
            else -> {
                val dialysis = dialysisRaw >= FLAG_TRUE_THRESHOLD
                // On dialysis the effective creatinine is set to 4.0 by definition.
                val effCreat = if (dialysis) MELD_DIALYSIS_CREATININE else creat
                val b = maxOf(bili, 1.0)
                val i = maxOf(inr, 1.0)
                val c = minOf(maxOf(effCreat, 1.0), MELD_CREATININE_CLAMP_MAX)
                val raw = MELD_COEF_BILIRUBIN * ln(b) + MELD_COEF_INR * ln(i) + MELD_COEF_CREATININE * ln(c) + MELD_INTERCEPT
                val v = minOf(maxOf(raw.roundToInt(), MELD_SCORE_MIN), MELD_SCORE_MAX)
                val band = when {
                    v < MELD_BAND_1_MAX -> "وفيات 3 أشهر نحو 2%"
                    v <= MELD_BAND_2_MAX -> "وفيات 3 أشهر نحو 6%"
                    v <= MELD_BAND_3_MAX -> "وفيات 3 أشهر نحو 20%"
                    v <= MELD_BAND_4_MAX -> "وفيات 3 أشهر نحو 53%"
                    else -> "وفيات 3 أشهر نحو 71%"
                }
                CalcOutcome.Value("MELD = $v — $band")
            }
        }
    }

    private fun calcMeldNa(inputs: Map<String, Double>): CalcOutcome {
        val meld = inputs["meld"]
        val na = inputs["na"]
        return when {
            meld == null || na == null -> missingInputs()
            else -> if (meld <= MELD_FLOOR_TRIGGER) {
                // F-10 (OPTN/UNOS documented floor rule): the MELD-Na
                // formula applies only when MELD > 11. At MELD <= 11 the
                // sodium adjustment is NOT applied and MELD-Na = MELD —
                // without this branch a low-MELD hyponatremic patient was
                // inflated absurdly (MELD 8 / Na 125 computed 21, not 8).
                val vFloor = minOf(maxOf(meld.roundToInt(), MELD_SCORE_MIN), MELD_SCORE_MAX)
                val floorBand = when {
                    vFloor < MELD_BAND_1_MAX -> "وفيات 3 أشهر نحو 2% (بمقياس MELD)"
                    vFloor <= MELD_BAND_2_MAX -> "وفيات 3 أشهر نحو 6% (بمقياس MELD)"
                    vFloor <= MELD_BAND_3_MAX -> "وفيات 3 أشهر نحو 20% (بمقياس MELD)"
                    vFloor <= MELD_BAND_4_MAX -> "وفيات 3 أشهر نحو 53% (بمقياس MELD)"
                    else -> "وفيات 3 أشهر نحو 71% (بمقياس MELD)"
                }
                CalcOutcome.Value("MELD-Na = $vFloor — $floorBand")
            } else {
                val naC = minOf(maxOf(na, MELD_NA_NA_CLAMP_MIN), MELD_NA_NA_CLAMP_MAX)
                val diff = MELD_NA_NA_CLAMP_MAX - naC
                val raw = meld + MELD_NA_COEF_NA_GAP * diff - MELD_NA_INTERACTION_COEF * meld * diff
                val v = minOf(maxOf(raw, MELD_SCORE_MIN_D), MELD_SCORE_MAX_D).roundToInt()
                val band = when {
                    v < MELD_BAND_1_MAX -> "وفيات 3 أشهر نحو 2% (بمقياس MELD)"
                    v <= MELD_BAND_2_MAX -> "وفيات 3 أشهر نحو 6% (بمقياس MELD)"
                    v <= MELD_BAND_3_MAX -> "وفيات 3 أشهر نحو 20% (بمقياس MELD)"
                    v <= MELD_BAND_4_MAX -> "وفيات 3 أشهر نحو 53% (بمقياس MELD)"
                    else -> "وفيات 3 أشهر نحو 71% (بمقياس MELD)"
                }
                CalcOutcome.Value("MELD-Na = $v — $band")
            }
        }
    }

    private fun calcFib4(inputs: Map<String, Double>): CalcOutcome {
        val age = inputs["age"]
        val ast = inputs["ast"]
        val alt = inputs["alt"]
        val platelets = inputs["platelets"]
        return when {
            age == null || ast == null || alt == null || platelets == null -> missingInputs()
            alt != null && alt <= 0.0 -> CalcOutcome.Rejected("ALT يجب أن يكون أكبر من صفر (يُستخدم تحت الجذر التربيعي وفي المقام)")
            platelets != null && platelets <= 0.0 -> CalcOutcome.Rejected("الصفيحات يجب أن تكون أكبر من صفر (تُستخدم في المقام)")
            else -> {
                val v = (age * ast) / (platelets * sqrt(alt))
                val rv = roundTo(v, 2)
                val band = when {
                    rv < FIB4_LOW_MAX -> "احتمال تليف متقدم منخفض"
                    rv <= FIB4_HIGH_MIN -> "غير حاسم، يلزم اختبار إضافي"
                    else -> "احتمال تليف متقدم مرتفع"
                }
                CalcOutcome.Value("FIB-4 = ${fmt(rv, 2)} — $band")
            }
        }
    }

    private fun calcApri(inputs: Map<String, Double>): CalcOutcome {
        val ast = inputs["ast"]
        val uln = inputs["uln"]
        val platelets = inputs["platelets"]
        return when {
            ast == null || uln == null || platelets == null -> missingInputs()
            uln != null && uln <= 0.0 -> CalcOutcome.Rejected("الحد الأعلى الطبيعي لـ AST يجب أن يكون أكبر من صفر (يُستخدم في المقام)")
            platelets != null && platelets <= 0.0 -> CalcOutcome.Rejected("الصفيحات يجب أن تكون أكبر من صفر (تُستخدم في المقام)")
            else -> {
                val v = ((ast / uln) / platelets) * PERCENT_FACTOR
                val rv = roundTo(v, 2)
                val band = when {
                    rv > 2.0 -> "تشمع مرجح"
                    rv > APRI_SIGNIFICANT_MIN -> "تليف مهم مرجح"
                    rv > APRI_INDETERMINATE_MIN -> "منطقة غير حاسمة"
                    else -> "تليف مهم مستبعد غالباً"
                }
                CalcOutcome.Value("APRI = ${fmt(rv, 2)} — $band")
            }
        }
    }

    private fun calcQtcBazett(inputs: Map<String, Double>): CalcOutcome {
        val qt = inputs["qt"]
        val rr = inputs["rr"]
        return when {
            qt == null || rr == null -> missingInputs()
            rr != null && rr <= 0.0 -> CalcOutcome.Rejected("فترة RR يجب أن تكون أكبر من صفر")
            else -> {
                val v = qt / sqrt(rr)
                val rv = roundTo(v, 0)
                val band = when {
                    rv > QTC_DANGER_MIN -> "خطر مرتفع لتورساد دي بوانت"
                    rv >= QTC_PROLONGED_MIN -> "مطول"
                    rv >= QTC_BORDERLINE_MIN -> "قريب من الحد الأعلى (طبيعي للنساء حتى 470)"
                    else -> "طبيعي"
                }
                CalcOutcome.Value("QTc (Bazett) = ${fmt(rv, 0)} ms — $band")
            }
        }
    }

    private fun calcQtcFridericia(inputs: Map<String, Double>): CalcOutcome {
        val qt = inputs["qt"]
        val rr = inputs["rr"]
        return when {
            qt == null || rr == null -> missingInputs()
            rr != null && rr <= 0.0 -> CalcOutcome.Rejected("فترة RR يجب أن تكون أكبر من صفر")
            else -> {
                val v = qt / rr.pow(1.0 / QTC_FRIDERICIA_CUBE_ROOT_DENOMINATOR)
                val rv = roundTo(v, 0)
                val band = when {
                    rv > QTC_DANGER_MIN -> "خطر مرتفع لتورساد دي بوانت"
                    rv >= QTC_PROLONGED_MIN -> "مطول"
                    rv >= QTC_BORDERLINE_MIN -> "قريب من الحد الأعلى (طبيعي للنساء حتى 470)"
                    else -> "طبيعي"
                }
                CalcOutcome.Value("QTc (Fridericia) = ${fmt(rv, 0)} ms — $band")
            }
        }
    }

    private fun calcMap(inputs: Map<String, Double>): CalcOutcome {
        val sbp = inputs["sbp"]
        val dbp = inputs["dbp"]
        return when {
            sbp == null || dbp == null -> missingInputs()
            else -> {
                val v = dbp + (sbp - dbp) / MAP_PULSE_PRESSURE_DIVISOR
                val rv = roundTo(v, 1)
                val band = when {
                    rv < MAP_LOW_MIN -> "أقل من 65: خطر نقص تروية الأعضاء"
                    rv < MAP_NORMAL_MIN -> "دون الطبيعي"
                    rv <= MAP_NORMAL_MAX -> "طبيعي"
                    else -> "مرتفع"
                }
                CalcOutcome.Value("MAP = ${fmt(rv, 1)} mmHg — $band")
            }
        }
    }

}
private object CalcBodySpecs {
    fun eval(specId: String, inputs: Map<String, Double>): CalcOutcome? {
        return when (specId) {
            "bmi" -> calcBmi(inputs)
            "bsa_mosteller" -> calcBsaMosteller(inputs)
            "ibw_devine" -> calcIbwDevine(inputs)
            "adjbw" -> calcAdjbw(inputs)
            "ca_phos_product" -> calcCaPhosProduct(inputs)
            "free_water_deficit" -> calcFreeWaterDeficit(inputs)
            "sodium_correction_limits" -> calcSodiumCorrectionLimits(inputs)
            "adrogue_madias" -> calcAdrogueMadias(inputs)
            "transferrin_saturation" -> calcTransferrinSaturation(inputs)
            else -> null
        }
    }

    private fun calcBmi(inputs: Map<String, Double>): CalcOutcome {
        val weight = inputs["weight"]
        val height = inputs["height"]
        return when {
            weight == null || height == null -> missingInputs()
            height != null && height <= 0.0 -> CalcOutcome.Rejected("الطول يجب أن يكون أكبر من صفر")
            else -> {
                val v = weight / (height * height)
                val rv = roundTo(v, 1)
                val band = when {
                    rv < BMI_UNDERWEIGHT_MAX -> "نقص وزن"
                    rv < BMI_NORMAL_MAX -> "طبيعي"
                    rv < BMI_OVERWEIGHT_MAX -> "زيادة وزن"
                    rv < BMI_OBESE_2_MIN -> "بدانة درجة أولى"
                    rv < BMI_OBESE_3_MIN -> "بدانة درجة ثانية"
                    else -> "بدانة درجة ثالثة"
                }
                CalcOutcome.Value("BMI = ${fmt(rv, 1)} kg/m² — $band")
            }
        }
    }

    private fun calcBsaMosteller(inputs: Map<String, Double>): CalcOutcome {
        val height = inputs["height"]
        val weight = inputs["weight"]
        return when {
            height == null || weight == null -> missingInputs()
            height != null && weight != null && height < 0.0 || weight < 0.0 -> CalcOutcome.Rejected("الطول والوزن يجب ألا يكونا قيمتين سالبتين")
            else -> {
                val v = sqrt(height * weight / MOSTELLER_DIVISOR)
                CalcOutcome.Value("BSA (Mosteller) = ${fmt(v, 2)} m²")
            }
        }
    }

    private fun calcIbwDevine(inputs: Map<String, Double>): CalcOutcome {
        val height = inputs["height"]
        val femaleRaw = inputs["female"]
        return when {
            height == null || femaleRaw == null -> missingInputs()
            else -> {
                val female = femaleRaw >= FLAG_TRUE_THRESHOLD
                val inches = height / CM_PER_INCH
                val base = if (female) IBW_FEMALE_BASE_KG else IBW_MALE_BASE_KG
                val v = base + IBW_PER_INCH_KG * (inches - IBW_REFERENCE_HEIGHT_IN)
                CalcOutcome.Value("IBW (Devine) = ${fmt(v, 1)} kg")
            }
        }
    }

    private fun calcAdjbw(inputs: Map<String, Double>): CalcOutcome {
        val ibw = inputs["ibw"]
        val actual = inputs["actual"]
        return when {
            ibw == null || actual == null -> missingInputs()
            else -> {
                if (actual <= ibw) {
                    CalcOutcome.Value("الوزن الفعلي (${fmt(actual, 1)} kg) لا يتجاوز المثالي — يُستخدم الوزن الفعلي عادة للجرعات بدل الوزن المعدل في هذه الحالة")
                } else {
                    val v = ibw + ADJUSTED_BW_FACTOR * (actual - ibw)
                    CalcOutcome.Value("الوزن المعدل = ${fmt(v, 1)} kg")
                }
            }
        }
    }

    private fun calcCaPhosProduct(inputs: Map<String, Double>): CalcOutcome {
        val ca = inputs["ca"]
        val phos = inputs["phos"]
        return when {
            ca == null || phos == null -> missingInputs()
            else -> {
                val v = ca * phos
                val rv = roundTo(v, 0)
                val band = when {
                    rv < CA_PHOS_GOAL_MAX -> "ضمن الهدف"
                    rv <= CA_PHOS_TARGET_MAX -> "أعلى من الهدف: خطر تكلس"
                    else -> "خطر شديد"
                }
                CalcOutcome.Value("حاصل الكالسيوم × الفوسفور = ${fmt(rv, 0)} mg²/dL² — $band")
            }
        }
    }

    private fun calcFreeWaterDeficit(inputs: Map<String, Double>): CalcOutcome {
        val weight = inputs["weight"]
        val na = inputs["na"]
        val factor = inputs["tbw_factor"]
        return when {
            weight == null || na == null || factor == null -> missingInputs()
            weight != null && weight <= 0.0 -> CalcOutcome.Rejected("الوزن يجب أن يكون أكبر من صفر")
            na != null && na <= NA_REFERENCE_MEQ_L -> CalcOutcome.Rejected("الصيغة لفرط صوديوم الدم فقط (Na > 140)؛ لا عجز ماء حر هنا")
            else -> {
                val tbw = weight * factor
                val v = tbw * (na / NA_REFERENCE_MEQ_L - 1.0)
                CalcOutcome.Value("عجز الماء الحر = ${fmt(v, 1)} L (TBW = ${fmt(tbw, 1)} L) — يقسّم على أكثر من يوم حسب حد التصحيح الآمن")
            }
        }
    }

    private fun calcSodiumCorrectionLimits(inputs: Map<String, Double>): CalcOutcome {
        val na = inputs["na"]
        return when {
            na == null -> missingInputs()
            else -> {
                val conservative = na + NA_CORRECTION_CONSERVATIVE_24H
                val absolute = na + NA_CORRECTION_ABSOLUTE_24H
                val h48 = na + NA_CORRECTION_48H
                CalcOutcome.Value(
                    "سقف 24 ساعة (محافظ، عالي الخطر) = ${fmt(conservative, 0)} mEq/L؛ السقف المطلق 24 ساعة = " +
                        "${fmt(absolute, 0)} mEq/L؛ سقف 48 ساعة = ${fmt(h48, 0)} mEq/L"
                )
            }
        }
    }

    private fun calcAdrogueMadias(inputs: Map<String, Double>): CalcOutcome {
        val infNa = inputs["infusate_na"]
        val serumNa = inputs["serum_na"]
        val tbw = inputs["tbw"]
        return when {
            infNa == null || serumNa == null || tbw == null -> missingInputs()
            tbw != null && tbw + 1.0 <= 0.0 -> CalcOutcome.Rejected("مجموع ماء الجسم TBW غير صالح: المقام (TBW + 1) يجب أن يكون أكبر من صفر")
            else -> {
                val v = (infNa - serumNa) / (tbw + 1.0)
                val rv = roundTo(v, 2)
                val dir = if (rv >= 0.0) "يرفع الصوديوم" else "يخفض الصوديوم"
                CalcOutcome.Value("تغير الصوديوم المتوقع = ${fmt(rv, 2)} mEq/L لكل لتر — $dir")
            }
        }
    }

    private fun calcTransferrinSaturation(inputs: Map<String, Double>): CalcOutcome {
        val iron = inputs["iron"]
        val tibc = inputs["tibc"]
        return when {
            iron == null || tibc == null -> missingInputs()
            tibc != null && tibc <= 0.0 -> CalcOutcome.Rejected("السعة الكلية لربط الحديد TIBC يجب أن تكون أكبر من صفر (تُستخدم في المقام)")
            else -> {
                val v = (iron / tibc) * PERCENT_FACTOR
                val rv = roundTo(v, 0)
                val band = when {
                    rv < TSAT_LOW_MAX -> "منخفض"
                    rv <= TSAT_NORMAL_MAX -> "طبيعي"
                    else -> "مرتفع (فرط حديد محتمل)"
                }
                CalcOutcome.Value("إشباع الترانسفيرين = ${fmt(rv, 0)}% — $band")
            }
        }
    }

}
private object CalcMetabolicSpecs {
    fun eval(specId: String, inputs: Map<String, Double>): CalcOutcome? {
        return when (specId) {
            "homa_ir" -> calcHomaIr(inputs)
            "ldl_friedewald" -> calcLdlFriedewald(inputs)
            "pao2_fio2_ratio" -> calcPao2Fio2Ratio(inputs)
            "alveolar_gas_pao2" -> calcAlveolarGasPao2(inputs)
            "aa_gradient" -> calcAaGradient(inputs)
            else -> null
        }
    }

    private fun calcHomaIr(inputs: Map<String, Double>): CalcOutcome {
        val insulin = inputs["insulin"]
        val glucose = inputs["glucose"]
        return when {
            insulin == null || glucose == null -> missingInputs()
            else -> {
                val v = (insulin * glucose) / HOMA_DIVISOR
                val rv = roundTo(v, 2)
                val band = when {
                    rv < 1.0 -> "حساسية جيدة"
                    rv <= HOMA_GRAY_ZONE_MAX -> "منطقة رمادية"
                    else -> "يرجح مقاومة إنسولين"
                }
                CalcOutcome.Value("HOMA-IR = ${fmt(rv, 2)} — $band (تقدير فقط، ليس تشخيصاً)")
            }
        }
    }

    private fun calcLdlFriedewald(inputs: Map<String, Double>): CalcOutcome {
        val tc = inputs["tc"]
        val hdl = inputs["hdl"]
        val tg = inputs["tg"]
        return when {
            tc == null || hdl == null || tg == null -> missingInputs()
            tg != null && tg >= FRIEDEWALD_TG_LIMIT -> CalcOutcome.Rejected("الغليسيريدات ≥ 400 mg/dL: معادلة فرايدوالد غير صالحة — قس LDL مباشرة")
            else -> {
                val v = tc - hdl - tg / TG_DIVISOR
                val rv = roundTo(v, 0)
                // Guard on the rounded (displayed) value: a raw result in (0, 0.5)
                // would otherwise display as "0 mg/dL — مثالي", the exact picture
                // this guard exists to prevent.
                if (rv <= 0.0) {
                    CalcOutcome.Rejected("النتيجة المحسوبة ≤ 0: الصيغة غير صالحة لهذه القيم — قس LDL مباشرة")
                } else {
                    val band = when {
                        rv < LDL_OPTIMAL_MAX -> "مثالي"
                        rv < LDL_NEAR_OPTIMAL_MAX -> "قريب من المثالي"
                        rv < LDL_BORDERLINE_MAX -> "مرتفع حدياً"
                        rv < LDL_HIGH_MAX -> "مرتفع"
                        else -> "مرتفع جداً"
                    }
                    CalcOutcome.Value("LDL = ${fmt(rv, 0)} mg/dL — $band")
                }
            }
        }
    }

    private fun calcPao2Fio2Ratio(inputs: Map<String, Double>): CalcOutcome {
        val pao2 = inputs["pao2"]
        val fio2 = inputs["fio2"]
        return when {
            pao2 == null || fio2 == null -> missingInputs()
            fio2 != null && fio2 <= 0.0 -> CalcOutcome.Rejected("FiO2 يجب أن تكون أكبر من صفر (تُستخدم في المقام)")
            else -> {
                val v = pao2 / fio2
                val rv = roundTo(v, 0)
                val band = when {
                    rv > PF_NORMAL_MIN -> "طبيعي تقريباً"
                    rv > PF_MILD_MAX -> "خفيف"
                    rv > PF_SEVERE_MAX -> "متوسط"
                    else -> "شديد"
                }
                CalcOutcome.Value("PaO2/FiO2 = ${fmt(rv, 0)} — $band")
            }
        }
    }

    private fun calcAlveolarGasPao2(inputs: Map<String, Double>): CalcOutcome {
        val fio2 = inputs["fio2"]
        val paco2 = inputs["paco2"]
        return when {
            fio2 == null || paco2 == null -> missingInputs()
            else -> {
                val v = fio2 * ALVEOLAR_PRESSURE_FACTOR - paco2 / RESPIRATORY_QUOTIENT
                CalcOutcome.Value("PAO2 = ${fmt(v, 1)} mmHg")
            }
        }
    }

    private fun calcAaGradient(inputs: Map<String, Double>): CalcOutcome {
        val fio2 = inputs["fio2"]
        val paco2 = inputs["paco2"]
        val pao2 = inputs["pao2"]
        val age = inputs["age"]
        return when {
            fio2 == null || paco2 == null || pao2 == null || age == null -> missingInputs()
            else -> {
                val pao2Alv = fio2 * ALVEOLAR_PRESSURE_FACTOR - paco2 / RESPIRATORY_QUOTIENT
                val v = pao2Alv - pao2
                val normal = age / EXPECTED_AA_AGE_DIVISOR + EXPECTED_AA_INTERCEPT
                val rv = roundTo(v, 1)
                val rNormal = roundTo(normal, 1)
                val band = if (rv <= rNormal) "ضمن الطبيعي التقريبي" else "مرتفع"
                CalcOutcome.Value(
                    "التدرج A-a = ${fmt(rv, 1)} mmHg (PAO2 = ${fmt(pao2Alv, 1)} mmHg؛ الطبيعي التقريبي لعمر " +
                        "${fmt(age, 0)} ≈ ${fmt(rNormal, 1)} mmHg) — $band"
                )
            }
        }
    }

}
private object CalcCriticalSpecs {
    fun eval(specId: String, inputs: Map<String, Double>): CalcOutcome? {
        return when (specId) {
            "oxygenation_index" -> calcOxygenationIndex(inputs)
            "maintenance_fluids_421" -> calcMaintenanceFluids421(inputs)
            "estimated_blood_volume" -> calcEstimatedBloodVolume(inputs)
            "shock_index" -> calcShockIndex(inputs)
            "reverse_shock_index" -> calcReverseShockIndex(inputs)
            else -> null
        }
    }

    private fun calcOxygenationIndex(inputs: Map<String, Double>): CalcOutcome {
        val fio2Pct = inputs["fio2_pct"]
        val mapAirway = inputs["map"]
        val pao2 = inputs["pao2"]
        return when {
            fio2Pct == null || mapAirway == null || pao2 == null -> missingInputs()
            pao2 != null && pao2 <= 0.0 -> CalcOutcome.Rejected("PaO2 يجب أن يكون أكبر من صفر (يُستخدم في المقام)")
            else -> {
                val v = (fio2Pct * mapAirway) / pao2
                val rv = roundTo(v, 0)
                val band = when {
                    rv < OI_MILD_MAX -> "خفيف نسبياً"
                    rv <= OI_MODERATE_MAX -> "متوسط"
                    else -> "شديد"
                }
                val extra = if (rv > OI_ECMO_THRESHOLD) " (فوق 40 كان عتبة تقليدية للنظر في ECMO عند حديثي الولادة والأطفال ضمن سياق كامل)" else ""
                CalcOutcome.Value("مؤشر الأكسجة = ${fmt(rv, 0)} — $band$extra")
            }
        }
    }

    private fun calcMaintenanceFluids421(inputs: Map<String, Double>): CalcOutcome {
        val weight = inputs["weight"]
        return when {
            weight == null -> missingInputs()
            else -> {
                val first10 = minOf(weight, FIRST_TIER_WEIGHT_LIMIT_KG) * ML_PER_KG_FIRST_TIER
                val second10 = minOf(maxOf(weight - FIRST_TIER_WEIGHT_LIMIT_KG, 0.0), SECOND_TIER_WEIGHT_SPAN_KG) * ML_PER_KG_SECOND_TIER
                val rest = maxOf(weight - SECOND_TIER_WEIGHT_LIMIT_KG, 0.0) * ML_PER_KG_REST_TIER
                val daily = first10 + second10 + rest
                val hourly = daily / HOURS_PER_DAY_D
                CalcOutcome.Value("سوائل الصيانة = ${fmt(daily, 0)} مل/يوم (≈ ${fmt(hourly, 1)} مل/ساعة)")
            }
        }
    }

    private fun calcEstimatedBloodVolume(inputs: Map<String, Double>): CalcOutcome {
        val weight = inputs["weight"]
        val factor = inputs["factor"]
        return when {
            weight == null || factor == null -> missingInputs()
            else -> {
                val v = weight * factor
                CalcOutcome.Value("حجم الدم المقدر = ${fmt(v, 0)} مل (≈ ${fmt(v / ML_PER_LITER, 1)} لتر)")
            }
        }
    }

    private fun calcShockIndex(inputs: Map<String, Double>): CalcOutcome {
        val hr = inputs["hr"]
        val sbp = inputs["sbp"]
        return when {
            hr == null || sbp == null -> missingInputs()
            sbp != null && sbp <= 0.0 -> CalcOutcome.Rejected("الضغط الانقباضي يجب أن يكون أكبر من صفر (يُستخدم في المقام)")
            else -> {
                val v = hr / sbp
                val rv = roundTo(v, 2)
                val band = when {
                    rv < SHOCK_INDEX_NORMAL_MAX -> "طبيعي تقريباً"
                    rv < SHOCK_INDEX_BORDERLINE_MAX -> "حدودي ويستدعي انتباهاً"
                    rv < 1.0 -> "غير طبيعي"
                    else -> "خطر مرتفع واضح"
                }
                CalcOutcome.Value("مؤشر الصدمة = ${fmt(rv, 2)} — $band")
            }
        }
    }

    private fun calcReverseShockIndex(inputs: Map<String, Double>): CalcOutcome {
        val sbp = inputs["sbp"]
        val hr = inputs["hr"]
        return when {
            sbp == null || hr == null -> missingInputs()
            hr != null && hr <= 0.0 -> CalcOutcome.Rejected("النبض يجب أن يكون أكبر من صفر (يُستخدم في المقام)")
            else -> {
                val v = sbp / hr
                val rv = roundTo(v, 2)
                val band = if (rv >= 1.0) "ضمن المقبول تقريباً" else "غير طبيعي"
                CalcOutcome.Value("مؤشر الصدمة المعكوس = ${fmt(rv, 2)} — $band")
            }
        }
    }

}

// Backwards-compatible wrapper: Value ← its text, Rejected ← null.
fun computeCalcSpec(specId: String, inputs: Map<String, Double>): String? =
    when (val outcome = evaluateCalcSpec(specId, inputs)) {
        is CalcOutcome.Value -> outcome.text
        is CalcOutcome.Rejected -> null
    }
