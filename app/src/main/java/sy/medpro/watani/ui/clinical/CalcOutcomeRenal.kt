package sy.medpro.watani.ui.clinical

import kotlin.math.pow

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

internal object CalcRenalSpecs {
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
                CalcOutcome.Value("eGFR = ${fmt(rv, 1)} mL/min/1.73 m² — ${egfrBand(rv)}")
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

internal object CalcCriticalSpecs {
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

/** CKD-EPI 2021 stage band for a rounded eGFR value (extracted
 * verbatim from calcEgfrCkdEpi2021 — same thresholds, same strings). */
private fun egfrBand(rv: Double): String = when {
    rv >= EGFR_G1_MIN -> "G1 (طبيعي أو مرتفع)"
    rv >= EGFR_G2_MIN -> "G2 (انخفاض خفيف)"
    rv >= EGFR_G3A_MIN -> "G3a (انخفاض خفيف إلى متوسط)"
    rv >= EGFR_G3B_MIN -> "G3b (انخفاض متوسط إلى شديد)"
    rv >= EGFR_G4_MIN -> "G4 (انخفاض شديد)"
    else -> "G5 (فشل كلوي)"
}
