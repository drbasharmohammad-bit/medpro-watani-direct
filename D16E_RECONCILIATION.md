# D16-E Reconciliation

## Fix: Detekt VariableNaming (CI run 47415317042, on head 29b2dbe)

CI run 47415317042 failed at the Detekt step only (compile, unit tests,
integration and all emulators green). Two new findings, both
`VariableNaming` in `MainViewModel.kt`, caused by widening the two backing
fields from `private` to `internal` for the extension files, which exposed
the `_`-prefixed names to the naming rule:

- Line 48: `internal val _uiState`
- Line 235: `internal val _activationPromptRequests`

### Renames (internal backing properties only, zero behaviour change)

| Before | After |
| --- | --- |
| `_uiState` | `uiStateFlow` |
| `_activationPromptRequests` | `activationPromptRequestsFlow` |

Both new names match `[a-z][A-Za-z0-9]*`. The public surfaces `uiState`
and `activationPromptRequests` are unchanged.

### Files updated (52 occurrences across 51 lines)

- `app/src/main/java/sy/medpro/watani/ui/viewmodel/MainViewModel.kt` — 35 occurrences (29 `uiStateFlow`, 6 `activationPromptRequestsFlow`)
- `app/src/main/java/sy/medpro/watani/ui/viewmodel/MainViewModelDownloads.kt` — 14 occurrences (13 `uiStateFlow`, 1 `activationPromptRequestsFlow`)
- `app/src/main/java/sy/medpro/watani/ui/viewmodel/MainViewModelPrefetch.kt` — 3 occurrences (3 `uiStateFlow`)

No test or androidTest file referenced the old names, so no test file was
touched. A grep over all Kotlin sources (main/test/androidTest) for
`_uiState` and `_activationPromptRequests` after the rename returns zero
remnants (the old names survive only in this document's before/after
record). No baseline change (baseline stays
at 149 entries), no `detekt.yml` change, no `@Suppress`.
