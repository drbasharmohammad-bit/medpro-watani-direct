# D16-F Reconciliation

## Fix: 31 compile errors in ui/host (CI run 47426353377, on head b648a09)

CI run 47426353377 failed at the Unit tests step with zero test rows:
`:app:compileDebugKotlin` died with 31 unique errors (repeated across the
step's 3 attempts), all in `app/src/main/java/sy/medpro/watani/ui/host/`.
Every fix is derived from the parent body verbatim
(`git show 18af038:app/src/main/java/sy/medpro/watani/MainActivity.kt`):
missing imports copied from the parent header, missing state passed with
the parent's ownership semantics, mangled bodies restored. Zero redesign,
zero behaviour change.

### Category 1 — imports / scope receivers that did not travel

- `ChromeHost.kt` — added `androidx.compose.animation.fadeIn`,
  `androidx.compose.animation.fadeOut`,
  `androidx.compose.foundation.clickable` (DrawerScrimHost body, verbatim
  from the parent header). The `align`/`weight` references are not imports
  in the parent — they are `BoxScope`/`RowScope` members that resolved
  because the parent bodies sat inside `Box`/`Row` lambdas; the extracted
  helpers regained exactly that receiver: `BoxScope.GirlSprigs`,
  `RowScope.BottomBarCell`, `BoxScope.BottomBarBadge`,
  `BoxScope.DrawerEdgeHost` (called from the root `Box` in MainActivity,
  as in the parent).
- `DrawerHost.kt` — same receiver restoration: `BoxScope.DrawerHost`
  (the sheet's `Modifier.align`, parent body sat in the root `Box`),
  `ColumnScope.DrawerSheetList` and `ColumnScope.DrawerSheetItems`
  (the `Modifier.weight(1f)` LazyColumn, parent body sat in the sheet
  `Column`). Added `BoxScope`/`ColumnScope` imports.
- `DetailHost.kt` — added `kotlinx.coroutines.launch` (parent header;
  `state.coroutineScope.launch` in UniSubjectsHost).
- `TopicHost.kt` — added `kotlinx.coroutines.launch` (parent header;
  `state.coroutineScope.launch` in topicCallbacks).
- `SessionEffects.kt` — added `kotlinx.coroutines.launch` (parent header;
  the bare `launch { }` inside the cases LaunchedEffect, whose receiver
  is the effect's CoroutineScope, exactly as in the parent).
- `SeasonalHost.kt` — added `androidx.compose.ui.graphics.toArgb`
  (parent header; `SeasonalCream.toArgb()`).
- A sweep of all remaining ui/host files for the same pattern (align,
  weight, matchParentSize, launch, clickable, fadeIn/fadeOut, toArgb)
  found no other unimported or out-of-scope reference.

### Category 2 — state that was not passed

- `CasesHost.kt:135/137` — `casesEntry` was the parent's local name for
  the cases manifest entry; the extracted `CasesDownloadHeader` had
  renamed its parameter to `entry`. Parameter renamed back to
  `casesEntry`; body verbatim.
- `ChromeHost.kt:152` — `BottomBarHost` reads `readerFullscreen`, which
  `BottomBarState` did not carry. Field added to `BottomBarState`
  (HostBundles.kt) and passed at the single construction site in
  MainActivity from the same `readerFullscreen` state the parent body
  read directly. MainActivity 760 → 761 lines (cap 780).
- `DrawerScreensClinical.kt:143` — the parent assigned the activity
  state `drawerScreen = "محاكاة المناوبة الليلية"`; routed through the
  existing bundle write `actions.onDrawerScreenChange(...)`, the exact
  pattern of every sibling branch in the same file.

### Category 3 — structural mangling

- `DrawerHost.kt:329` — `DrawerSheetItems` carried a duplicated stray
  `} else {` line between the search-results branch and the groups
  branch. Removed; the if/else structure now matches the parent
  LazyColumn body verbatim.
- `DetailHost.kt:68 and :132` — two named-argument left-hand sides were
  written as `state.downloadedSections = state.downloadedSections`
  (parsed as an assignment to a `val`). Restored to the parent's form:
  the argument name `downloadedSections` with the value
  `state.downloadedSections`, in `HomeDownloadState` (UniSubjectsHost)
  and `FullDawraDetailState` (FullDawraDetailHost).

### Category 4 — bundle lambda type mismatches

- `TopicHost.kt:96/:148` — `TopicCallbacks.onYearClick` was typed
  `(String, String) -> Unit`; the screen and `viewModel.openYearQuiz`
  both take the year as `Int` (parent body verbatim). Field retyped to
  `(Int, String) -> Unit` in HostBundles.kt.
- `TabHost.kt:163` — `HomeScreen.onTabSelected` expects
  `(AppTab) -> Unit`; the bundle carries `requestTab: (AppTab) -> Boolean`.
  Restored the parent's exact call form `onTabSelected = { actions.requestTab(it) }`.
- The suspend-call errors at TopicHost.kt:102, DetailHost.kt:77/83 and
  SessionEffects.kt:230/231 were downstream of the missing `launch`
  imports in Category 1 and are cured by them.

### Verification (local build is impossible in this environment)

- Every edited body compared against the parent text at 18af038.
- Import-vs-reference inventory run per host file; brace balance holds
  in every host file; no duplicate imports.
- All host files ≤ 780 lines and ≤ 10 functions; MainActivity.kt is
  761 lines. No test files touched, no detekt baseline change (stays
  149), no detekt.yml change, no new `@Suppress`.

## Second fix: single SuspiciousIndentation lint error (CI run 47428006925, on head 9cd6e7e)

CI run 47428006925 failed the build job at the Lint step only (compile,
unit, integration and all emulators green). The lint report carried
exactly one new error: `SuspiciousIndentation` at
`ui/host/ChromeHost.kt:158` — the `Surface(` statement of `BottomBarHost`
sat at the same indentation as its braceless guard
`if (!state.readerFullscreen)` (line 157).

- Compared against the parent (`git show 18af038:.../MainActivity.kt`,
  bottomBar body, lines 1658-1659): the parent is braceless too, and its
  `Surface(` sits at the SAME indentation as the `if` (36 spaces both) —
  the extraction had in fact preserved the parent's flat shape verbatim;
  the shape only became lint-visible once the body stood as a top-level
  function body. (The diagnosis' premise of a deeper parent indent does
  not hold; recorded here so the record matches the source.)
- Fix (formatting only): the whole `Surface(...)` statement — lines
  158-211 of ChromeHost.kt — shifted one level deeper (+4 spaces), so
  the guarded statement is now visibly inside the `if`. No braces added,
  no tokens, logic or statement order changed: `git diff -w` on the file
  is empty.
- Sweep of all ui/host files for the same braceless-if/flat-body
  pattern: one further instance exists, unflagged by lint —
  `ChromeHost.kt:108` `if (!state.readerFullscreen && !state.isLandscape)`
  with `SlimMainBar(` at the same indentation (identical to the parent's
  topBar body, lines 1632-1633). Left untouched: lint is comprehensive
  and reported one error only. The remaining braceless ifs in ui/host
  (ChromeHost.kt:414, DrawerHost.kt:133, ReferralHost.kt:47) carry their
  body on the same line and are not this pattern.

## Fix 3: 6 new detekt findings in ui/host (CI run 47432914571, on head 5ad8641)

CI run 47432914571 was green everywhere (emulators 11/11, unit,
integration, lint) except the Detekt step: 6 NEW findings, all in the
new ui/host files. All cured in code; baseline.xml untouched (stays
149), no detekt.yml change, no new @Suppress. Bodies verbatim, zero
behaviour change. No local detekt run is possible (no gradle wrapper
in the repo — CI-only build), so every number below is a static count
from the source; CI is the judge.

1. LongParameterList — ChromeHost.kt:278 BottomBarCell (6 params:
   tab, label, selected, badgeCount, girlMode, onSelect). The five
   value params are now one `private data class BottomBarCellState`
   built at the single call site with the identical values in the
   identical order; signature 6 -> 2 params (cell, onSelect). Body
   verbatim, reading cell.* (10 reference sites). ChromeHost
   423 -> 427 lines, functions 9 -> 9 (a data class is not a
   function).
2. CyclomaticComplexMethod — DrawerHost.kt:390 drawerItemIcon,
   complexity 28 (threshold 15). The `when` is a pure value table,
   so it is now a table: `private val DRAWER_ITEM_ICONS` with the
   same 26 title->icon pairs in the same order (verified pairwise
   equal against the old branches, including the duplicated
   LocalHospital value), and the function is one lookup with the
   same `else` fallback (Icons.Default.Logout). Complexity 28 -> 2.
   No icon value changed. DrawerHost 495 -> 495 lines, functions
   9 -> 9 (a property is not a function, so no TooManyFunctions
   risk from helper extraction).
3. MatchingDeclarationName — ThemeHost.kt:16: the file's single
   top-level declaration is ThemeModeState. File renamed with
   `git mv` to ThemeModeState.kt; content byte-identical, 59 lines.
4. UnusedParameter — DetailHost.kt:96 FullDawraListHost `screen`:
   verified against the parent body (18af038, the
   `is ScreenState.FullDawraList` branch): the branch never reads
   `screen` there either — the extraction dropped no use. Param and
   its call-site argument removed; the function is private, so no
   public signature changes. DetailHost 189 -> 188 lines.
5. UnusedParameter — TabHost.kt:221 ToolsTabHost `state`: verified
   against the parent `AppTab.TOOLS` branch, which reads only
   context-derived values, never the tab state. Param and its
   call-site argument removed; private function. TabHost stays
   301 lines (signature/call-site lines shortened in place).
6. UnusedParameter — WhatsNewHost.kt:19 WhatsNewHost `context`:
   verified against the parent block — `context` was used only by
   the onDismiss lambda, which stayed in MainActivity; the host
   body never used it. Param, its named call-site argument in
   MainActivity, and the now-unused `android.content.Context`
   import removed. Signature change documented: WhatsNewHost is
   `internal` (module-visible), called from exactly one site
   (MainActivity), updated in this same commit. WhatsNewHost
   38 -> 36 lines; MainActivity -1 line.

No baseline entry is freed by any removal: the three unused
parameters were function-private (2) / module-internal (1), none was
covered by a baseline entry (the findings were new, unbaselined).
