# D16-G Reconciliation

## Fix 5: 4 new detekt findings only (CI run 47455923475, on head 1a2dc4f)

Unit tests, emulators and lint were all green in run 47455923475;
the build failed at the Detekt step only, on 4 new findings. All
three cures are literal body extractions / a pure rename — zero
behaviour change, no condition, value or order touched:

1. `CyclomaticComplexMethod` (16 > 15) + `NestedBlockDepth` —
   `PdfViewerPages.kt:94 handlePointerFrame`: the verbatim
   `if (oldDist > 0f && newDist > 0f) { … }` pinch-zoom block
   (distance/centre scale check, anchored-pan application,
   consume) moved to a new same-file helper
   `PdfReaderScope.applyPinchZoom(oldDist, newDist, oldC, newC,
   down)` (5 parameters, the exact values the block used).
   `handlePointerFrame` complexity 16 → 11, its deepest nesting
   drops by the two extracted levels; the helper's complexity
   is 6 and its nesting depth 3.
2. `LongMethod` (62 > 60) — `PdfViewerEffects.kt:29
   PdfBookOpenEffect`: the verbatim contiguous text-highlights
   load block (length-aware key, legacy-key migration, armored
   catch) moved to a new same-file helper
   `PdfOpenScope.loadTextHighlightsOnOpen()` (no parameters —
   it reads the same scope members). `PdfBookOpenEffect`
   counted length 62 → 43; the helper's counted length is 21.
3. `MatchingDeclarationName` — `PdfOpenedBook.kt:24`: the
   file's only declaration is `OpenedBook`; the file is renamed
   `PdfOpenedBook.kt` → `OpenedBook.kt` (`git mv`, content
   byte-identical, including its `PdfDocument` field — the
   reader invariant is untouched: no new
   `io.legere.pdfiumandroid` reference anywhere, and neither
   helper names the type).

### Bounds check (fix 5)

- File lengths after the fix: PdfViewerPages 459, PdfViewerEffects
  355, OpenedBook 29 — all ≤ 780.
- Function counts: PdfViewerPages 9 → 10, PdfViewerEffects 8 → 9
  — both ≤ 10 (detekt fires at 11).
- New helpers: parameters ≤ 5, complexity ≤ 6, counted length
  ≤ 38 (`applyPinchZoom`), nesting ≤ 3.
- `config/detekt/baseline.xml` untouched: 147 entries.
  No `detekt.yml` change, no new `@Suppress`, no test edits.

## Fix 4: same 4 unit-test failures — the preamble's captured pdfiumDoc lambda field, PdfViewerScreen line 402 (CI run 47452448291, on head 457c2f8)

Fix 3 (457c2f8) removed every PdfDocument instruction from the
effects/bundles bodies, but the same 4 tests failed again in run
47452448291, and that run's trace pins the mechanism exactly:
`PdfViewerScreen(PdfViewerScreen.kt:402)` →
`loadClass(io.legere.pdfiumandroid.PdfDocument)`, first in-repo
frame ours. Line 402 was `this.getPdfiumDoc = { pdfiumDoc }`
inside the unconditional `PdfTextFxScope().apply { ... }`
preamble construction. Root cause, proven against the parent
(d4b2544): the host's local state was still declared
`var pdfiumDoc by remember { mutableStateOf<PdfDocument?>(null) }`,
so the lambda `{ pdfiumDoc }` is a synthetic class carrying a
capture field of the document's static type; creating it at
composable entry — for every book, corrupt ones included —
made the Robolectric classloader rewrite that synthetic class
and load PdfDocument (class file 65.0, Java 21) on the Java 17
unit-test runtime. At the parent no document-capturing lambda
was built in the preamble at all: the touches sat inside
effect/branch lambdas created only after a successful open, so
the tests were green. Fixes 2 and 3 removed the type from the
signatures and the bodies but left the preamble captures (the
line-402 textFxScope one first, then the same shape in the
open/render/reader scope wirings and the OpenedBook-typed
PdfOpenScope fields) — every unconditional capture of the
document broke entry the same way. No test was edited; no
UnsupportedClassVersionError is swallowed anywhere.

### The generalised invariant after this fix (grep-verifiable)

No class created or invoked on the composable's unconditional
entry path may carry any reference to the whole
io.legere.pdfiumandroid package — not in a field, a signature,
an instruction, or a captured-lambda field. The document lives
in a holder that names no engine type (PdfDocSlot, below); the
scopes capture the holder alone; the casts back to the real
type live only in PdfEngineTouch.kt and PdfPageRender.kt, as
after fix 3.

### Captures / fields converted to the holder

1. New `PdfDocSlot` (own file PdfDocSlot.kt, 29 lines):
   `internal class PdfDocSlot { var doc by mutableStateOf<Any?>(null) }`
   — the snapshot-state semantics are preserved literally: a
   value change triggers exactly the recompositions the old
   `mutableStateOf<PdfDocument?>` did, and conditional reads
   (`!= null`) work on Any? with no cast; engine paths receive
   `slot.doc` as-is.
2. PdfViewerScreen: the local state declaration
   `var pdfiumDoc by remember { mutableStateOf<PdfDocument?>(null) }`
   and its `io.legere.pdfiumandroid.PdfDocument` import are
   deleted; the host now holds
   `val pdfDocSlot = remember { PdfDocSlot() }`. PdfViewerScreen
   now has ZERO references to PdfDocument / pdfiumandroid,
   code or comment — the fix-3 "parent-identical import + state
   declaration" exception is gone, superseded by this fix.
3. PdfTextFxScope (PdfViewerBundles.kt): field
   `getPdfiumDoc: () -> Any?` (whose wiring lambda was the
   line-402 culprit) → `docSlot: PdfDocSlot`;
   `val pdfiumDoc: Any? get() = docSlot.doc`. Screen wiring:
   `this.getPdfiumDoc = { pdfiumDoc }` → `this.docSlot = pdfDocSlot`.
4. PdfRenderScope: same conversion (`getPdfiumDoc` field →
   `docSlot`); Screen wiring inside the page-stack branch
   converted identically.
5. PdfReaderScope: same conversion (`getPdfiumDoc` field →
   `docSlot`); Screen wiring converted identically. Readers in
   PdfViewerPages.kt / PdfViewerEffects.kt / PdfPageRender.kt
   keep reading the scopes' `pdfiumDoc` property (now backed by
   the slot) — bodies verbatim.
6. PdfOpenScope: `openBook: suspend () -> OpenedBook` →
   `suspend () -> Any?` and `applyOpenedBook: (OpenedBook) -> Unit`
   → `(Any?) -> Unit` — OpenedBook's own class (whose field is
   the document) is no longer named by any scope built in the
   preamble; it stays a top-level class in PdfOpenedBook.kt,
   loaded only when PdfEngineTouch constructs it on the open
   path. The Screen's apply lambda no longer touches
   `book.document` etc.; it calls the new
   `unpackOpenedBook(book, pdfDocSlot, { parcelFd = it },
   { pageSizesPt = it }, { totalPages = it })` in
   PdfEngineTouch.kt, whose body performs the parent's four
   fold assignments verbatim and in order (descriptor,
   `slot.doc = opened.document`, page sizes, page count) after
   the file's only OpenedBook cast (`book as? OpenedBook`).
7. Dispose close (PdfViewerScreen): the onDispose body read
   the typed local and called `docToClose?.close()` — a
   document instruction in the entry file. It now reads
   `pdfDocSlot.doc` (Any?) and calls the new
   `closePdfBook(docToClose, fdToClose)` in PdfEngineTouch.kt,
   whose body is the verbatim parent sequence (PdfiumGate.run,
   document close then descriptor close, each with its own
   `catch (_: Exception)`); the caller still launches it on
   the same detached IO scope.

Cast sites after this fix — unchanged in number and place:
PdfEngineTouch.kt (open construction, text-layer checkcast at
line 166, dispose close cast at line 155, OpenedBook cast at
line 126) and PdfPageRender.kt (render checkcast, line 38).
No new cast in any other file.

### Proof grep — every remaining pdfiumandroid reference in ui/library, classified

```
PdfViewerBundles.kt:32   — KDoc comment only, zero code references. ENTRY FILE — COMMENTS ONLY.
PdfPageRender.kt:9       — import serving the render-path checkcast (line 38). RENDER PATH ONLY.
PdfOpenedBook.kt:4       — import serving OpenedBook.document (line 26); own file, loaded only when PdfEngineTouch.openPdfBook constructs it. OPEN PATH ONLY.
PdfEngineTouch.kt:5,6    — imports (PdfDocument + PdfiumCore) serving this file's open/text/close casts. OPEN/TEXT/CLOSE PATH ONLY.
PdfEngineTouch.kt:13,64  — comments only.
PdfViewerScreen.kt       — ZERO references (pdfiumandroid and PdfDocument, code or comment).
PdfDocSlot.kt            — ZERO pdfiumandroid references (the word PdfDocument appears in 2 explanatory comment lines only; zero code references).
PdfViewerEffects.kt      — ZERO references.
PdfViewerChrome.kt       — ZERO references.
PdfViewerPanels.kt       — ZERO references.
PdfViewerPages.kt        — ZERO references.
PdfViewerDialogs.kt      — ZERO references.
PdfTextLayer.kt          — ZERO references.
```

Counts: 7 grep hits for `pdfiumandroid` in ui/library total
(1 comment in Bundles, 2 comments + 2 imports in EngineTouch,
1 import in PageRender, 1 import in OpenedBook); 18 hits for
`PdfDocument` in ui/library total, of which every code
reference sits in PdfEngineTouch.kt / PdfPageRender.kt /
PdfOpenedBook.kt and every entry-file hit is a comment
(Bundles 6, DocSlot 2).

### Bounds check (fix 4)

- File lengths: PdfViewerScreen 751, PdfViewerBundles 419,
  PdfEngineTouch 170, PdfDocSlot 29, PdfOpenedBook 29,
  PdfPageRender 178, PdfViewerEffects 351, PdfViewerChrome 352,
  PdfViewerPanels 484, PdfViewerPages 449, PdfViewerDialogs 245,
  PdfTextLayer 241 — all ≤ 780.
- Function counts per file ≤ 10 everywhere (EngineTouch 4 —
  openPdfBook, unpackOpenedBook, closePdfBook,
  loadPdfiumTextIndex; DocSlot 0; Effects 8, Chrome 10 and
  Panels 10 unchanged).
- `config/detekt/baseline.xml` untouched: 147 entries. No
  detekt.yml change, no new @Suppress, no test edits, no
  UnsupportedClassVersionError swallowed anywhere.

## Fix 3: same 4 unit-test failures — PdfDocument loaded from PdfViewerScreen line 402 via the effects file (CI runs 47444321679 + 47448791730, on head c63b689)

Fix 2 (c63b689) carried Any? through every scope signature, but the
same 4 tests failed again in run 47448791730 with the same
UnsupportedClassVersionError, and that run's trace pins the load
exactly: `PdfViewerScreen(PdfViewerScreen.kt:402)` →
`ClassLoader.loadClass(PdfDocument)`. Line 402 is the
unconditional call `textFxScope.PdfTextLayerEffect()`. Root cause,
proven by comparison with the parent (d4b2544): fix 2 removed
PdfDocument from the scope signatures but left instructions that
touch the type inside the bodies of PdfViewerEffects.kt —
`val doc = pdfiumDoc as? PdfDocument` (line 226, a checkcast that
did not exist at the parent, where the document was statically
typed) and the `OpenedBook` class with its
`val document: PdfDocument` field in the same file. Loading /
verifying the effects file class at the first (unconditional)
call therefore dragged PdfDocument in, even for a corrupt book.
At the parent no instruction touching PdfDocument existed
outside lambdas / paths loaded only on an actual open, so the
tests were green. No test was edited; no
UnsupportedClassVersionError is swallowed anywhere.

### The invariant after this fix (grep-verifiable)

1. Zero code references to PdfDocument (import / signature /
   body / cast / field) in every file loaded at composable
   entry: PdfViewerEffects.kt, PdfViewerBundles.kt,
   PdfViewerChrome.kt, PdfViewerPanels.kt, PdfViewerPages.kt,
   PdfViewerDialogs.kt, PdfTextLayer.kt. (Documentation
   comments are allowed and are the only mentions left, in
   PdfViewerBundles.kt.)
2. PdfViewerScreen.kt keeps only what the parent had
   literally: the state declaration
   `var pdfiumDoc by remember { mutableStateOf<PdfDocument?>(null) }`
   (line 142 = parent line 303) plus its import. The fix-2
   wiring cast `{ pdfiumDoc = it as? PdfDocument }` is gone.
3. Every instruction touching PdfDocument lives only in
   classes loaded on a successful open/render path:
   PdfPageRender.kt (render path, pre-existing) and the new
   PdfEngineTouch.kt, which is never called directly from an
   entry-loaded file — PdfViewerScreen stores lambdas that
   call it (PdfOpenScope.openBook / applyOpenedBook,
   PdfTextFxScope.loadPdfiumIndex), built where the parent
   built their counterparts (the text-layer lambda beside the
   text-layer state, the open wiring beside the open scope),
   and invoked only under the parent's exact conditions: the
   open lambda inside the open effect's LaunchedEffect, the
   text-index lambda inside the text-layer effect under
   `firstPagePainted && textLayerState == LOADING`
   (parent line 579-580 condition, unchanged).
4. OpenedBook is a top-level class in its own file
   (PdfOpenedBook.kt) — not inside any effects/UI file loaded
   at entry.

### References moved

1. `OpenedBook` (KDoc + declaration, `val document: PdfDocument`):
   PdfViewerEffects.kt → new PdfOpenedBook.kt (its own file).
2. The PDFium open body (PdfiumGate.run wrapper, descriptor
   open, PdfiumCore.newDocument, page count, per-page sizes,
   OpenedBook construction — verbatim, comments included):
   PdfViewerEffects.kt PdfBookOpenEffect → new
   PdfEngineTouch.kt `openPdfBook(context, pdfFile)`. The
   effect keeps its armor verbatim around the stored lambda:
   `val opened = runCatching { openBook() }`, then the same
   fold; the four state assignments of the fold's onSuccess
   (parcelFd / pdfiumDoc / pageSizesPt / totalPages, same
   order) now run through the stored `applyOpenedBook` lambda
   built by PdfViewerScreen, whose body is the parent's fold
   assignments (`pdfiumDoc = book.document`, no cast).
3. The text-layer checkcast + Pdfium load
   (`val doc = pdfiumDoc as? PdfDocument` +
   `PdfiumTextEngine.load(...)` under runCatching, verbatim):
   PdfViewerEffects.kt PdfTextLayerEffect → new
   PdfEngineTouch.kt `loadPdfiumTextIndex(context, pdfFile,
   pdfiumDoc: Any?, pageSizesPt)`. The effect keeps its key,
   condition and fallback logic verbatim and now reads
   `val fromPdfium = loadPdfiumIndex(pdfiumDoc)`.
4. PdfViewerScreen.kt wiring: the `setPdfiumDoc` cast lambda
   is deleted; PdfOpenScope loses `setPdfiumDoc`/`pdfiumDoc`
   (Any?) and gains `openBook: suspend () -> OpenedBook` +
   `applyOpenedBook: (OpenedBook) -> Unit`; PdfTextFxScope
   gains `loadPdfiumIndex: suspend (Any?) -> BookTextIndex?`.
   Both lambdas are wired in PdfViewerScreen exactly where
   their scopes are built (textFxScope at the old line-402
   call site, openScope beside the other open wiring).
5. PdfViewerEffects.kt drops the now-unused PdfDocument /
   PdfiumCore / ParcelFileDescriptor / PdfPagePoints imports
   (the last two served only the moved open body / OpenedBook).

### Proof grep — every remaining PdfDocument reference in app/src/main/java, classified

```
data/PdfiumTextEngine.kt:6,93,136,160,172,240  — engine's own file (pre-existing at parent); called only from PdfEngineTouch.loadPdfiumTextIndex, i.e. after a successful open + first paint. OPEN/RENDER PATH ONLY.
ui/firstaid/FirstAidSectionScreen.kt:5,929     — separate First Aid reader (pre-existing at parent, untouched by D16-G). NOT the Watani reader entry path.
ui/library/PdfViewerBundles.kt:30,32,40,45     — KDoc comments only, zero code references. ENTRY FILE — COMMENTS ONLY.
ui/library/PdfViewerScreen.kt:43               — import serving the state declaration below. ENTRY FILE — PARENT-IDENTICAL.
ui/library/PdfViewerScreen.kt:142              — state declaration, byte-identical to parent d4b2544 line 303. ENTRY FILE — PARENT-IDENTICAL.
ui/library/PdfOpenedBook.kt:4,26               — import + OpenedBook.document field; own file, loaded only when PdfEngineTouch.openPdfBook constructs it. OPEN PATH ONLY.
ui/library/PdfEngineTouch.kt:5,120             — import + the text-layer checkcast; this file is reached only via the stored openBook / loadPdfiumIndex lambdas. OPEN/TEXT PATH ONLY. (Lines 13,18,20 are comments.)
ui/library/PdfPageRender.kt:9,38               — import + render-path checkcast (pre-existing fix-2 site); runs only after a successful open. RENDER PATH ONLY.
ui/library/PdfViewerEffects.kt                 — ZERO references (code or comment).
ui/library/PdfViewerChrome.kt                  — ZERO references.
ui/library/PdfViewerPanels.kt                  — ZERO references.
ui/library/PdfViewerPages.kt                   — ZERO references.
ui/library/PdfViewerDialogs.kt                 — ZERO references.
ui/library/PdfTextLayer.kt                     — ZERO references.
```

Counts: 23 grep hits in the whole main tree; in the reader's
entry-loaded files exactly 6 hits, of which 4 are comments
(Bundles) and 2 are the parent's own import + state
declaration (Screen). Every code touch of the type sits in
PdfEngineTouch.kt / PdfOpenedBook.kt / PdfPageRender.kt /
PdfiumTextEngine.kt — open/render/text paths only.

### Bounds check

- File lengths: PdfViewerScreen 748, PdfViewerBundles 404,
  PdfViewerEffects 351, PdfEngineTouch 124, PdfOpenedBook 29,
  PdfPageRender 178, PdfViewerChrome 352, PdfViewerPanels 484,
  PdfViewerPages 449, PdfViewerDialogs 245, PdfTextLayer 241 —
  all ≤ 780.
- Function counts per file ≤ 10 everywhere (Effects 8,
  EngineTouch 2, Chrome 10 and Panels 10 unchanged).
- `config/detekt/baseline.xml` untouched: 147 entries. No
  detekt.yml change, no new @Suppress, no test edits, no
  UnsupportedClassVersionError swallowed anywhere.


## Fix 2: 4 unit-test failures — UnsupportedClassVersionError at composable entry (CI run 47444321679, on head 6c0ca95)

CI run 47444321679 was green everywhere except the build job's unit
tests: 783 tests, 4 failures, identical on all 3 attempts —
`ReaderTakeoverIntegrationTest` (corruptBookResolvesToOpenErrorNeverPagePreparing,
readerReportsTakeoverOnOpenErrorStateOnMissingFileAndRestoresOnExit,
validBookWithUnavailableEngineResolvesToOpenErrorNeverCrash) and
`FreeBankGateIntegrationTest`
(readerLandsOnAnExplicitErrorStateForAnUnreadableBook), all with
`java.lang.UnsupportedClassVersionError: io/legere/pdfiumandroid/PdfDocument
has been compiled by a more recent version of the Java Runtime
(class file version 65.0), this version of the Java Runtime only
recognizes class file versions up to 61.0`, first in-repo frame
`PdfViewerScreenKt.PdfViewerScreen`. Diagnosis: the split (e70da0f,
plus fix 6c0ca95) put PdfDocument into the field/property/lambda
signatures of scope classes that PdfViewerScreen constructs the
moment the composable is entered, so merely entering the composable
loaded PdfDocument (Java 21 bytecode) on the unit-test runtime
(Java 17) — before the book-open effect's armored first touch could
turn engine failure into the reader's visible error state, which is
the exact behaviour the 4 tests pin. At the parent (d4b2544) the
same tests were green: the document was a local
`var pdfiumDoc by remember { mutableStateOf<PdfDocument?>(null) }`
of the single PdfViewerScreen file (parent line 303), no type
built at entry carried it, and its first engine touch was inside
the guarded open code (parent lines ~750-790). No test was edited;
no UnsupportedClassVersionError is swallowed anywhere (the parent
never reached it, and neither does this fix).

### References moved (9 PdfDocument references + 1 type)

All in `PdfViewerBundles.kt` — every scope signature that carried
PdfDocument now carries Any? instead; the document is cast back
only inside the engine files, behind the parent's guarded
first-touch boundary:

1. `PdfOpenScope.setPdfiumDoc: (PdfDocument?) -> Unit` → `(Any?) -> Unit`
   and `PdfOpenScope.pdfiumDoc: PdfDocument?` → `Any?` (Bundles,
   was lines 96-97). Parent position: no such type existed — the
   open effect wrote the parent's local pdfiumDoc directly.
2. `PdfTextFxScope.getPdfiumDoc: () -> PdfDocument?` →
   `() -> Any?` and `PdfTextFxScope.pdfiumDoc: PdfDocument?` →
   `Any?` (was lines 127-128). Parent position: the text-layer
   code read the same local inside the reader body.
3. `PdfRenderScope.getPdfiumDoc: () -> PdfDocument?` →
   `() -> Any?` and `PdfRenderScope.pdfiumDoc: PdfDocument?` →
   `Any?` (was lines 149-150).
4. `PdfReaderScope.getPdfiumDoc: () -> PdfDocument?` →
   `() -> Any?` and `PdfReaderScope.pdfiumDoc: PdfDocument?` →
   `Any?` (was lines 214-215).
5. The Bundles `import io.legere.pdfiumandroid.PdfDocument` is
   deleted; the file now names PdfDocument in a KDoc note only.

Cast-back sites (the only places the real type reappears, all
behind the first-touch boundary or inside a wiring lambda):

6. `PdfViewerEffects.kt` (text-layer effect):
   `val doc = pdfiumDoc` → `val doc = pdfiumDoc as? PdfDocument`,
   + the PdfDocument import — this file already held the engine's
   first touch (PdfiumCore, the open effect).
7. `PdfPageRender.kt` (render pipeline, runs only after a
   successful open): `val doc = pdfiumDoc ?: return null` →
   `val doc = pdfiumDoc as? PdfDocument ?: return null`,
   + the PdfDocument import.
8. `PdfViewerScreen.kt` (open-scope wiring lambda):
   `this.setPdfiumDoc = { pdfiumDoc = it }` →
   `{ pdfiumDoc = it as? PdfDocument }` — behind a lambda whose
   signature names no PdfDocument, per the cure's terms. The
   host's own state declaration (line 142) is byte-identical to
   the parent's line 303 and stays.

Type moved home:

9. `OpenedBook` (carrying `val document: PdfDocument`): moved
   verbatim (KDoc + declaration) from `PdfViewerModels.kt` to
   `PdfViewerEffects.kt`, beside PdfBookOpenEffect — its only
   constructor. Parent position: `private data class OpenedBook`
   at PdfViewerScreen.kt lines 210-215 of d4b2544, in the reader's
   own file next to the open code that produced it. The now-unused
   PdfDocument / ParcelFileDescriptor / PdfPagePoints imports
   left PdfViewerModels.kt with it.

Unchanged by design: PdfReaderScope's renderPageBitmapFn delegate
(added by fix 6c0ca95) — its signature `(Int, Float, Int, Int) ->
Bitmap?` names no PdfDocument, and with item 4 above the class it
lives on no longer carries the class either. All bodies, values
and ordering otherwise verbatim; zero behaviour change on a real
device (the casts succeed by construction: the only writer of the
document is the open effect, storing book.document).

### Bounds check (fix 2)

- File lengths: PdfViewerScreen 739 (unchanged, ≤ 780),
  PdfViewerBundles 398, PdfViewerEffects 436, PdfPageRender 178,
  PdfViewerModels 86 — all ≤ 780; no file gains a function
  (OpenedBook is a data class), so every scope stays ≤ 10
  functions by detekt's count.
- `config/detekt/baseline.xml` untouched: 147 entries, same keys;
  no detekt.yml change; no new @Suppress; no test edits.

## Fix: 21 compile errors in ui/library (CI run 47442676266, on head e70da0f)

CI run 47442676266 failed at the build job's compile step with zero test
rows: `:app:compileDebugKotlin` died with 21 unique errors (repeated
across the step's attempts) in the 6 new files of the PdfViewerScreen
split. Every fix is derived from the parent body verbatim
(`git show d4b2544:app/src/main/java/sy/medpro/watani/ui/library/PdfViewerScreen.kt`):
the constants, bodies and values are the parent's; only the visibility,
receivers and wiring the split dropped are restored. Zero redesign,
zero behaviour change, no test edits, no baseline change (147 entries,
same keys), no detekt.yml change, no new @Suppress.

### Category 1 — file-private constants the siblings cannot see (8 errors)

`PdfViewerEffects.kt:138/250/326/349`, `PdfViewerPages.kt:198/246`:
`DEFAULT_PAGE_WIDTH_PT`, `DEFAULT_PAGE_HEIGHT_PT`,
`SELECTION_MISS_HINT_MS`, `READER_MAX_CACHED_BITMAPS`,
`READER_HIRES_DEBOUNCE_MS`, `READER_PAGE_GAP_DP` were declared
`private const val` in their home file `PdfViewerScreen.kt` (in the
parent they sat in the same file as every use). Widened to
`internal const val` in `PdfViewerScreen.kt` only — same names, same
values (595 / 842 / 2500L / 6 / 250L / 6), same KDoc blocks.

### Category 2 — scope receivers that did not travel (9 errors)

`PdfViewerChrome.kt:48/101/181`, `PdfViewerPanels.kt:63/157/211/241/280/426`:
the `Modifier.align` calls are not imports — `align` is a `BoxScope`
member that resolved in the parent because the bodies sat inside the
reader's root `Box` lambda. Restored exactly that, following the
split's own `PdfViewerChrome` shape (`BoxScope` receiver + `scope`
parameter + `with(scope)` body):

- Added `androidx.compose.foundation.layout.BoxScope` import to
  `PdfViewerChrome.kt` (its `PdfViewerChrome` declaration already
  named the receiver) and to `PdfViewerPanels.kt`.
- `PdfTopBar`, `PdfToolsPanel` (Chrome) and `PdfBottomBar`,
  `PdfZoomPopup`, `PdfBrightnessPopup`, `PdfBookmarksPanel`,
  `PdfSearchPanel`, `PdfHighlightPanel` (Panels) changed from
  `PdfReaderScope.PdfX()` to `BoxScope.PdfX(scope: PdfReaderScope)`
  with the verbatim body under `with(scope) { … }`; the 8 call sites
  in `PdfViewerChrome` pass `scope`. Bodies byte-identical inside the
  wrapper; nested calls (`PdfTopBarActions`, `PdfBottomBarTail`,
  `PdfSearchHitRow`, the tools rows) resolve through `with(scope)`
  unchanged.

### Category 3 — public members exposing the internal receiver (2 errors)

`PdfPageRender.kt:31/87`: `renderPageBitmap` and `renderStage` were
public extensions on the internal `PdfRenderScope`. Both marked
`internal`; bodies untouched (the sibling `recycleAfterFrame` was
already `internal`).

### Category 4 — lateinit on a value-class type (1 error)

`PdfViewerBundles.kt:179`: `lateinit var highlightMarkColor: Color` —
`Color` is a value class, and `lateinit` is forbidden on
value-class-typed properties. Least-touch equivalent: the property is
now `var highlightMarkColor: Color = Color.Unspecified`. The parent
wires it at scope construction (`PdfViewerScreen.kt:647`, before any
composition reads it — its only readers are in `PdfTextLayer.kt`), so
the default is never observed; the class itself keeps its shape and
every other field is untouched.

### Category 5 — receiver mismatch on the hi-res render call (1 error)

`PdfViewerEffects.kt:363`: `PdfHiResEffects` (receiver
`PdfReaderScope`) called `renderPageBitmap(...)`, which is a
`PdfRenderScope` extension — in the parent it was a sibling local
function of the same file. Cured at the receiver, not the call site,
by extending the bundle pattern the split already uses for
`renderStage`/`recycleAfterFrame`: `PdfReaderScope` gains a
`lateinit var renderPageBitmapFn: suspend (Int, Float, Int, Int) -> Bitmap?`
plus a delegating member `suspend fun renderPageBitmap(page, scaleFactor,
targetWidthPx = 0, maxPixels = 0)` carrying the extension's exact
signature (the effect's call uses named arguments, which a lambda
property cannot accept). Wired in `PdfViewerScreen.kt` beside the two
existing wirings:
`this.renderPageBitmapFn = { page, scale, targetWidth, maxPx -> with(renderScope) { renderPageBitmap(page, scale, targetWidth, maxPx) } }`.
The call at `PdfViewerEffects.kt:363` is byte-identical.

### Bounds check

- File lengths after the fix: PdfViewerScreen 739, PdfViewerBundles
  386, PdfViewerChrome 352, PdfViewerPanels 484, PdfPageRender 177 —
  all ≤ 780.
- Function counts unchanged in Chrome (10) and Panels (10);
  PdfReaderScope gains exactly 1 member function (its first), no
  TooManyFunctions risk.
- `config/detekt/baseline.xml` untouched: 147 entries, same keys (no
  baseline entry names any of the touched files/functions, verified by
  grep before editing).
- No test files touched; the e70da0f call-site adaptations stand.
