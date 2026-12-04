package sy.medpro.watani.ui.features

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

// Wave 5 cluster 5 batch 5.2 detekt cure: AbgInputState moved
// out of AbgLabParts.kt into the file of its own name.
// Verbatim move; behaviour unchanged.

/** The ABG lab's five slider values, hoisted by AbgLabScreen. */
internal class AbgInputState {
    var ph by mutableFloatStateOf(DEFAULT_PH)
    var pco2 by mutableFloatStateOf(DEFAULT_PCO2)
    var hco3 by mutableFloatStateOf(DEFAULT_HCO3)
    var na by mutableFloatStateOf(DEFAULT_NA)
    var cl by mutableFloatStateOf(DEFAULT_CL)
}
