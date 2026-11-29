package sy.medpro.watani.ui.davidson

import java.io.File

/** The Davidson section's destinations (build 1.2.57): the
 * two language tracks, one chapter's track home, the deep
 * unit player, the three chapter layers, the immersive
 * emergency mode, the unit's study screens, and the chapter
 * booklet in the app's unified PDF reader. */
sealed interface DavDest {
    data object Tracks : DavDest
    data class Track(val lang: String) : DavDest
    /** One chapter's home inside a track (build 1.2.60 — the
     * track screen itself is now the whole-course map). */
    data class Chapter(val lang: String, val chapter: Int) : DavDest
    data class Unit(val lang: String, val unitId: String, val startBlock: Int) : DavDest
    /** A chapter layer; [chapter] filters its items to that
     * chapter (null = the whole file, the resume path). */
    data class Layer(val lang: String, val file: String, val chapter: Int? = null) : DavDest
    /** The emergency room; [chapter] filters its drills to
     * that chapter (null = every chapter's drills). */
    data class Emergency(val lang: String, val chapter: Int? = null) : DavDest
    data class Cards(val lang: String, val unitId: String) : DavDest
    data class Case(val lang: String, val unitId: String) : DavDest
    data class BigCase(val lang: String, val unitId: String) : DavDest
    data class Zubda(val lang: String, val unitId: String) : DavDest
    data class Exit(val lang: String, val unitId: String) : DavDest
    data class Cumulative(val lang: String) : DavDest
    data class Pdf(val file: File, val title: String) : DavDest
}
