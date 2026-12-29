# 04 — Analysis & documentation

Analyze/optimize produce a result; Documentation displays it read-only.

## UI + files

| Piece | File | Role |
|-------|------|------|
| Screen shell | `ui/screens/documentation/DocumentationScreen.kt` | top bar (share, copy, open-in-editor), tab state, `callableNames`, function sheet state |
| Tabs | `OverviewTab.kt`, `ExplanationTab.kt`, `CodeTab.kt`, `FunctionsTab.kt` | Overview = explanation + commented code; Explanation; Code (commented/optimized toggle); Functions list |
| Shared bits | `DocumentationCommon.kt` | copy button, hint, section headers used by tabs |
| Payload | `DocumentationPayload.kt` | `fromAnalysis`, `fromOptimization`, `fromHistory`, `fromShare` factories → one immutable payload; `deriveFunctionsFromCommentedCode` fallback in `data/api/FunctionFallback.kt` |
| Function detail | `FunctionDetailSheet.kt`, `FunctionDetailView.kt` | call popup sheet (`FunctionDetailSheet`) and full function page (`FunctionDetailView`) |
| Tappable names | `CallableCode.kt` | `buildCallableCode`, `codeMask`, `isDefinition`, `CallableCodeBlock` — deep dive: [../CALLABLE_CODE.md](../CALLABLE_CODE.md) |
| Enter animation | `DocumentationTransition.kt` | screen slide/fade on arrival (the old explanation typewriter animation was removed; explanation is now plain `Text`) |

## Data

- Produced in `EditorViewModel` via `CodeRepository`: `POST analyze`,
  `POST optimize`, `POST validate-code`, `POST defects` (models `AnalyzeModels.kt`).
  `MainApp` stores the payload (`pendingDoc`) and sets `docOriginScreen` so Back
  returns to Editor/History/Shared.
- History rows re-derive functions from the saved commented code
  (`deriveFunctionsFromCommentedCode`) because function arrays are not stored
  server-side in history.
- `callableNames` = analysis + optimization function names; empty ⇒ code renders
  as plain text (old payloads). `enableCalls = isShowingCommentedCode` is true on
  either annotated view (the original commented code or the optimized rewrite), not
  on arbitrary text. Flags in `DocumentationScreen.kt`: `SHOW_FUNCTIONS_TAB = false`
  (Functions tab hidden) and `SHOW_CALLABLE_CALLS = true` (tappable names on).
- Defects are supplementary: a failed defects call never fails analyze/optimize.

## Update UI design

- Tab look/labels: `TabRow` in `DocumentationScreen.kt`; tab bodies in their files.
- Explanation card/code card surfaces, borders, copy buttons: `OverviewTab.kt` /
  `CodeTab.kt` + shared pieces in `DocumentationCommon.kt` (one place = all tabs).
- Tappable-name colour/underline: the `SpanStyle` in `buildCallableCode`
  (`CppThemePrimary` + `TextDecoration.Underline`); call-vs-definition linking is
  the `.filterNot { isDefinition(...) }` line — see CALLABLE_CODE.md.
- Function sheet: `FunctionDetailSheet.kt` layout literals.
- Screen enter animation: `DocumentationTransition.kt` (durations/offsets there).

## Hide / unhide

- **A tab:** remove its `Tab(...)` + `when` branch in `DocumentationScreen.kt`
  (level 2). Keep the tab composable file — unhide = git revert / re-add.
- **Tappable names:** pass `enableCalls = false`, or `callableNames = emptySet()`
  (whole block goes plain), or delete the `isDefinition` filter to link
  definitions too. All documented in CALLABLE_CODE.md §“implement again on all”.
- **Copy / share / open-in-editor top-bar actions:** remove that `IconButton` in
  `DocumentationScreen.kt`; callbacks (`onOpenInEditor` etc.) then become unused.
- **Enter animation:** replace `DocumentationEnterTransition { … }` with the bare
  content call in `DocumentationScreen.kt`.

## Show on another screen

- Best reuse: build a `DocumentationPayload` (factories in
  `DocumentationPayload.kt`) and navigate to `Screen.Documentation` — you get tabs,
  callable names and function sheets for free. FromShare/FromHistory are the
  templates for “data that is not a fresh analysis”.
- Just the code block: call `CallableCodeBlock(code, names, onCallClick)` with any
  code + name set; empty names = plain text. Just the card chrome: copy the
  `Surface(BorderStroke, RoundedCornerShape(12.dp))` pattern from OverviewTab.
