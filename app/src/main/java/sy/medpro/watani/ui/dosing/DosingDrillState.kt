package sy.medpro.watani.ui.dosing

import sy.medpro.watani.data.DosingDrillDto

/** The bundled card state of the dosing drill card (batch 5.4
 * §3.1(P)): the drill, its position in the session, the session size
 * and the current choice; the choose/next callbacks stay separate. */
internal data class DosingDrillState(
    val drill: DosingDrillDto,
    val position: Int,
    val total: Int,
    val chosen: Int?
)
