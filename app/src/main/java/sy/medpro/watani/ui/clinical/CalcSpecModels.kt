package sy.medpro.watani.ui.clinical

import android.content.Context
import com.squareup.moshi.JsonClass
import sy.medpro.watani.data.BundledJsonContent

// 1.2.70 C4: the calculator-spec DTOs, unchanged from their
// set1.kt home (the compute layer — calcCompute / scoreCompute /
// calcCatalog — binds these exact shapes). The 56 SPECS
// themselves are no longer Kotlin literals: they live in
// assets/calc_set1.json + assets/calc_set2.json (converted 1:1
// from the old set1.kt/set2.kt lists) and load through the one
// bundled-content reader. Set membership is unchanged: set 1 is
// renal/metabolic/endocrine/cardiac, set 2 the rest, and the
// catalog still counts 56 specs by these ids.

// 1.2.74: @JsonClass so these specs survive R8 even without the
// package keep (same two-layer pattern as the PDF DTOs in 1.2.37).
@JsonClass(generateAdapter = true)
data class CalcInputSpec(val key: String, val labelAr: String, val unit: String, val min: Double?, val max: Double?, val default: Double?)

@JsonClass(generateAdapter = true)
data class CalcSpec(
    val id: String,
    val titleAr: String,
    val formula: String,
    val inputs: List<CalcInputSpec>,
    val interpretation: String,
    val source: String,
    val workedExample: String
)

/** All 56 descriptive calculator specs (set1 + set2), in the
 * original order, from the bundled JSON assets. */
fun calcSpecs(context: Context): List<CalcSpec> =
    BundledJsonContent.loadList(context, "calc_set1.json", CalcSpec::class.java) +
        BundledJsonContent.loadList(context, "calc_set2.json", CalcSpec::class.java)
