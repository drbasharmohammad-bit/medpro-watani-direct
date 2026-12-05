# D16-H Reconciliation

## Fix 1: 1 new detekt finding only (CI run 47460934156, on head 14c82be)

Unit tests, emulators (11/11) and lint were all green in run
47460934156; the build failed at the Detekt step only, on 1 new
finding:

- `MatchingDeclarationName` — `ui/tips/TipsScreens.kt:68`: after
  the D16-H split, the file's only top-level type declaration was
  `internal sealed interface TipsRoute`, which the file name does
  not match.

Cure (literal move, zero behaviour change): the `TipsRoute`
declaration moved verbatim — its attached KDoc plus the sealed
interface with its 5 nested types (`Subjects`, `Subject`,
`Section`, `Add`, `Mine`), 22 lines — to the new same-package file
`ui/tips/TipsRoute.kt` (24 lines: package header + the verbatim
segment; no imports needed, the nested types use only
`data object` / `data class`). The segment was diffed
byte-identical against the parent. `TipsScreens.kt` keeps the
remaining screens and now holds zero top-level type declarations,
so the finding drops; every `TipsRoute` use site is in the same
package and is untouched (no import changes anywhere).

### Bounds check (fix 1)

- File lengths after the fix: TipsRoute 24, TipsScreens 398 → 375
  — both ≤ 780.
- `config/detekt/baseline.xml` untouched: 146 entries.
  `config/file-length-baseline.txt` untouched (settled when the
  wave exits). No `detekt.yml` change, no new `@Suppress`,
  no test edits.
