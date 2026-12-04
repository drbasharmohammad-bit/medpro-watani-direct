package sy.medpro.watani.ui.drawer

// Wave 5 cluster 5 batch 5.2 detekt cure: the activation
// screen's three state setters, bundled so the attempt
// helpers in DrawerActivationParts.kt stay under the
// parameter threshold.
internal class ActivationUiCallbacks(
    val setLoading: (Boolean) -> Unit,
    val setStatus: (String) -> Unit,
    val setActivated: (Boolean) -> Unit
)
