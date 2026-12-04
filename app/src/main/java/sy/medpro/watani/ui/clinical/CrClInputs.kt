package sy.medpro.watani.ui.clinical

/** CrCl inputs + derived value (batch 5.6 bundle). */
internal data class CrClInputs(
    val ageYears: Float,
    val weightKg: Float,
    val serumCreatinine: Float,
    val isFemale: Boolean,
    val crCl: Float
)
