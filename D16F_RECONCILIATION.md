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
