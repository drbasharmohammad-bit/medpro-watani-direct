package sy.medpro.watani.ui.clinical

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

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

internal object CalcLiverCardioSpecs {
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
        val rejection = fenaRejection(pcr, pna, ucr)
        return when {
            una == null || pcr == null || pna == null || ucr == null -> missingInputs()
            rejection != null -> rejection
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
        val rejection = feureaRejection(pcr, purea, ucr)
        return when {
            uurea == null || pcr == null || purea == null || ucr == null -> missingInputs()
            rejection != null -> rejection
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
        val rejection = meldRejection(bili, inr, creat)
        return when {
            bili == null || inr == null || creat == null || dialysisRaw == null -> missingInputs()
            rejection != null -> rejection
            else -> {
                val dialysis = dialysisRaw >= FLAG_TRUE_THRESHOLD
                // On dialysis the effective creatinine is set to 4.0 by definition.
                val effCreat = if (dialysis) MELD_DIALYSIS_CREATININE else creat
                val b = maxOf(bili, 1.0)
                val i = maxOf(inr, 1.0)
                val c = minOf(maxOf(effCreat, 1.0), MELD_CREATININE_CLAMP_MAX)
                val raw = MELD_COEF_BILIRUBIN * ln(b) + MELD_COEF_INR * ln(i) + MELD_COEF_CREATININE * ln(c) + MELD_INTERCEPT
                val v = minOf(maxOf(raw.roundToInt(), MELD_SCORE_MIN), MELD_SCORE_MAX)
                CalcOutcome.Value("MELD = $v — ${meldBand(v)}")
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
                CalcOutcome.Value("MELD-Na = $vFloor — ${meldNaBand(vFloor)}")
            } else {
                val naC = minOf(maxOf(na, MELD_NA_NA_CLAMP_MIN), MELD_NA_NA_CLAMP_MAX)
                val diff = MELD_NA_NA_CLAMP_MAX - naC
                val raw = meld + MELD_NA_COEF_NA_GAP * diff - MELD_NA_INTERACTION_COEF * meld * diff
                val v = minOf(maxOf(raw, MELD_SCORE_MIN_D), MELD_SCORE_MAX_D).roundToInt()
                CalcOutcome.Value("MELD-Na = $v — ${meldNaBand(v)}")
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
internal object CalcBodySpecs {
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
                    CalcOutcome.Value(
                        "الوزن الفعلي (${fmt(actual, 1)} kg) لا يتجاوز المثالي — يُستخدم الوزن الفعلي عادة " +
                            "للجرعات بدل الوزن المعدل في هذه الحالة"
                    )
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
internal object CalcMetabolicSpecs {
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

/** FENa positivity guards (extracted verbatim from calcFena — same
 * order, same strings); null when every input is usable. */
private fun fenaRejection(pcr: Double?, pna: Double?, ucr: Double?): CalcOutcome.Rejected? = when {
    pcr != null && pcr <= 0.0 -> CalcOutcome.Rejected("كرياتينين المصل يجب أن يكون أكبر من صفر")
    pna != null && pna <= 0.0 -> CalcOutcome.Rejected("صوديوم المصل يجب أن يكون أكبر من صفر")
    ucr != null && ucr <= 0.0 -> CalcOutcome.Rejected("كرياتينين البول يجب أن يكون أكبر من صفر")
    else -> null
}

/** FEUrea positivity guards (extracted verbatim from calcFeurea —
 * same order, same strings); null when every input is usable. */
private fun feureaRejection(pcr: Double?, purea: Double?, ucr: Double?): CalcOutcome.Rejected? = when {
    pcr != null && pcr <= 0.0 -> CalcOutcome.Rejected("كرياتينين المصل يجب أن يكون أكبر من صفر")
    purea != null && purea <= 0.0 -> CalcOutcome.Rejected("يوريا المصل يجب أن تكون أكبر من صفر")
    ucr != null && ucr <= 0.0 -> CalcOutcome.Rejected("كرياتينين البول يجب أن يكون أكبر من صفر")
    else -> null
}

/** MELD positivity guards (extracted verbatim from calcMeld — same
 * order, same strings); null when every input is usable. */
private fun meldRejection(bili: Double?, inr: Double?, creat: Double?): CalcOutcome.Rejected? = when {
    bili != null && bili <= 0.0 -> CalcOutcome.Rejected("البيليروبين يجب أن يكون أكبر من صفر (تُستخدم قيمته في لوغاريتم)")
    inr != null && inr <= 0.0 -> CalcOutcome.Rejected("INR يجب أن يكون أكبر من صفر (تُستخدم قيمته في لوغاريتم)")
    creat != null && creat <= 0.0 -> CalcOutcome.Rejected("الكرياتينين يجب أن يكون أكبر من صفر (تُستخدم قيمته في لوغاريتم)")
    else -> null
}

/** MELD mortality band (extracted verbatim from calcMeld — same
 * thresholds, same strings). */
private fun meldBand(v: Int): String = when {
    v < MELD_BAND_1_MAX -> "وفيات 3 أشهر نحو 2%"
    v <= MELD_BAND_2_MAX -> "وفيات 3 أشهر نحو 6%"
    v <= MELD_BAND_3_MAX -> "وفيات 3 أشهر نحو 20%"
    v <= MELD_BAND_4_MAX -> "وفيات 3 أشهر نحو 53%"
    else -> "وفيات 3 أشهر نحو 71%"
}

/** MELD-Na mortality band (extracted verbatim from calcMeldNa —
 * same thresholds, same strings, used by both its branches). */
private fun meldNaBand(v: Int): String = when {
    v < MELD_BAND_1_MAX -> "وفيات 3 أشهر نحو 2% (بمقياس MELD)"
    v <= MELD_BAND_2_MAX -> "وفيات 3 أشهر نحو 6% (بمقياس MELD)"
    v <= MELD_BAND_3_MAX -> "وفيات 3 أشهر نحو 20% (بمقياس MELD)"
    v <= MELD_BAND_4_MAX -> "وفيات 3 أشهر نحو 53% (بمقياس MELD)"
    else -> "وفيات 3 أشهر نحو 71% (بمقياس MELD)"
}
