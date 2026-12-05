package sy.medpro.watani.ui.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// D16-G fix 4 (CI run 47452448291): the untyped holder for the
// open document. See PdfViewerBundles.kt for the full invariant:
// no class created or invoked on the composable's unconditional
// entry path may carry any reference to the engine's document
// type — not in a field, a signature, an instruction, or a
// captured-lambda field. The previous local state
// (mutableStateOf<PdfDocument?>) forced every lambda that read
// it in the PdfViewerScreen preamble (first of all the line-402
// textFxScope getPdfiumDoc lambda) to be a synthetic class with
// a document-typed capture field, so merely entering the
// composable loaded the document class (Java 21 bytecode) on
// the Java 17 unit-test runtime. This holder names no engine
// type at all: the scopes capture the holder alone and read /
// write the document through it as Any?, and the snapshot-state
// semantics are preserved literally — doc is a
// mutableStateOf<Any?>, so a change of value triggers exactly
// the recompositions the old mutableStateOf<PdfDocument?> did.
// The real type is restored only by the casts inside
// PdfEngineTouch.kt (open / text / close) and
// PdfPageRender.kt (render), on their guarded paths.
internal class PdfDocSlot {
    var doc by mutableStateOf<Any?>(null)
}
