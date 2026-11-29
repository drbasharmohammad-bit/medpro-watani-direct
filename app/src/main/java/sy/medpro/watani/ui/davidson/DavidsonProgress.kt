package sy.medpro.watani.ui.davidson

import sy.medpro.watani.data.DavidsonAccess
import sy.medpro.watani.data.DavidsonLayerDto
import sy.medpro.watani.data.DavidsonStore

/**
 * Build 1.2.60 — the chapter-progress arithmetic shared by
 * the course map and the chapter home: every component is a
 * (done, total) pair computed from ONE chapter's filtered
 * layer items and the student's recorded progress, matched
 * by global item index so filtering never renumbers.
 */

/** One seen-style layer's (done, total) pair for ONE
 * chapter: the file's items are filtered to the chapter,
 * and the seen set is matched by global index. */
fun davSeenComponent(
    store: DavidsonStore,
    lang: String,
    file: String,
    layers: Map<String, DavidsonLayerDto>,
    chapter: Int?
): Pair<Int, Int> {
    val layer = layers[file] ?: return 0 to 0
    val items = DavidsonAccess.layerItemsForChapter(layer, chapter)
    val seen = store.seenLayerItems(lang, file)
    return items.count { it.index in seen } to items.size
}

/** The emergency layer's (assessed, total) pair for ONE
 * chapter, same filtering rule. */
fun davDrillComponent(
    store: DavidsonStore,
    lang: String,
    layers: Map<String, DavidsonLayerDto>,
    chapter: Int?
): Pair<Int, Int> {
    val layer = layers[DavidsonAccess.EMERGENCY_FILE] ?: return 0 to 0
    val items = DavidsonAccess.layerItemsForChapter(layer, chapter)
    val assessed = store.drillKnown(lang) + store.drillReview(lang)
    return items.count { it.index in assessed } to items.size
}

/** A (done, total) component counts as complete only when it
 * exists and everything in it is done. */
fun davComponentDone(component: Pair<Int, Int>): Boolean =
    component.second > 0 && component.first >= component.second
