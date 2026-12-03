package sy.medpro.watani.ui.offline

// Wave5-C4 sidecar constants for OfflineMedicalEncyclopediaScreens.kt
// (frozen file, zero headroom). Values byte-identical to the literals
// replaced.

// ABG interpreter: fallback inputs and interpretation thresholds.
internal const val ABG_PH_DEFAULT = 7.40f
internal const val ABG_PCO2_DEFAULT_MMHG = 40f
internal const val ABG_HCO3_DEFAULT_MEQ_L = 24f
internal const val ABG_NA_DEFAULT_MEQ_L = 140f
internal const val ABG_CL_DEFAULT_MEQ_L = 104f
internal const val ABG_PH_ACIDOSIS_LIMIT = 7.35f
internal const val ABG_PH_ALKALOSIS_LIMIT = 7.45f
internal const val ABG_HCO3_LOW_LIMIT_MEQ_L = 22f
internal const val ABG_ANION_GAP_HIGH_LIMIT_MEQ_L = 12f
internal const val ABG_PCO2_HIGH_LIMIT_MMHG = 45f
internal const val ABG_HCO3_HIGH_LIMIT_MEQ_L = 26f
internal const val ABG_PCO2_LOW_LIMIT_MMHG = 35f

// Study-planner phase weight percents, in phase order
// (internal medicine / surgery / pediatrics / ob-gyn / minors /
// revision) — the STUDY_PHASE_WEIGHTS list in the screen file.
internal const val PHASE_WT_INTERNAL = 30
internal const val PHASE_WT_SURGERY = 25
internal const val PHASE_WT_PEDS = 15
internal const val PHASE_WT_OBGYN = 15
internal const val PHASE_WT_MINORS = 5
internal const val PHASE_WT_REVISION = 10

internal const val PERCENT_FACTOR = 100
internal const val PHASE_COUNT = 6
internal const val PHASE_INDEX_OBGYN = 3
internal const val PHASE_INDEX_MINORS = 4
internal const val PHASE_INDEX_REVISION = 5

// Planner preset chips: exam days 15, 30, 45, 60, 75, 90 and daily
// hours 4, 6, 8, 10, 12 — generated from the step/bounds so the
// option lists carry no literals of their own.
internal const val DAY_OPTION_STEP_DAYS = 15
internal const val DAY_OPTION_COUNT = 6
internal const val HOURS_OPTION_MIN = 4
internal const val HOURS_OPTION_MAX = 12
internal val PLANNER_DAY_OPTIONS: List<Int> =
    (1..DAY_OPTION_COUNT).map { it * DAY_OPTION_STEP_DAYS }
internal val PLANNER_HOUR_OPTIONS: List<Int> =
    (HOURS_OPTION_MIN..HOURS_OPTION_MAX step 2).toList()

// STEMI table: width weight of the artery column.
internal const val ARTERY_COLUMN_WEIGHT = 1.2f
