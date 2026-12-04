# D16-G Reconciliation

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
