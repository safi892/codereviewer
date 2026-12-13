# 03 — Code input & editor (incl. MultiFile)

CodeInput collects pasted/uploaded code; Editor edits it, validates, analyses,
optimizes, saves, shares. MultiFile dedupes multiple files.

## UI + files

| Piece | File | Key functions |
|-------|------|---------------|
| Code input | `ui/screens/codeinput/CodeInputScreen.kt` | `CodeInputScreen(onBack, onAnalyze, onOpenEditor)` |
| Editor screen | `ui/screens/editor/EditorScreen.kt` | editor surface, top bar (More menu: Share code / Save As), Analyze/Optimize actions |
| Editor state | `ui/screens/editor/EditorViewModel.kt` | `EditorViewModel` (below) |
| MultiFile | `ui/screens/multifile/MultiFileScreen.kt` | `MultiFileScreen(onBack)` |

Top bar note: the Editor uses a **MoreVert dropdown** (Share code, Save As) because
seven labelled icons do not fit a phone width. Adding an action = one dropdown item.

## Data

`EditorViewModel` owns editor state and calls `CodeRepository`:

- `POST analyze` — `analyzeCurrentCode(...)` → full analysis (`AnalyzeResponse`)
- `POST optimize` — `optimizeCurrentCode(...)` → `OptimizeResponse`
- `POST validate-code` — debounced `validate(text)` → syntax errors + suggested fix;
  `applySuggestedFix()` applies it
- `POST defects` — supplementary; failure returns null, never fails the screen

File ops are local: `loadFile(Uri)`, `saveToUri/saveCurrentFile`, `newFile()`,
`openContent(content, fileName)` (used when opening a favourite/shared file).
Initial content arrives via `MainApp` (`pendingEditorContent` +
`pendingEditorContentKey`, consumed by `onInitialContentConsumed`).

**MultiFile exception:** `MultiFileScreen` calls `RetrofitClient.api.deduplicate(...)`
directly (`POST deduplicate`) instead of going through a repository. It works, but
new code should follow the `CodeRepository`/`ShareRepository` pattern
(`Result<T>`, IO dispatcher, parsed errors).

## Update UI design

- Editor surface colours/sizing: literals + theme tokens inside `EditorScreen.kt`;
  editor text stays monospace — keep that when restyling.
- Top-bar actions: the dropdown items and their icons in `EditorScreen.kt`.
- Validation error/fix UI: state comes from `EditorViewModel.uiState`-style fields;
  colours are `MaterialTheme.colorScheme.error` etc. at the call site.
- CodeInput cards/buttons: `UploadCard` (SharedComponents.kt:169) is shared —
  restyle there affects every upload surface; per-screen text/icons are arguments.

## Hide / unhide

- **Editor action (e.g. Share):** remove its dropdown item / button in
  `EditorScreen.kt` (level 2). The callback and repository stay; unhide = restore
  the item. For a switchable version, add an `AppConfig.SHOW_EDITOR_SHARE` const
  and wrap the item in `if (...) { item(...) }` — dropdown items can be conditional.
- **Validation panel:** stop calling `validate()` (delete the call in
  `onEditorTextChanged`) or hide its composable; the endpoint keeps working.
- **Whole Editor/MultiFile screen:** per README level 3 (remove `MainApp` branch +
  entry callbacks `onOpenEditor` / `onOpenMultiFile`).

## Show on another screen

- Open the editor with preset content: set `pendingEditorContent` /
  `pendingEditorFileName` in `MainApp` and switch to `Screen.Editor` (exactly what
  Favourites and CodeInput do).
- Reuse the editor’s load/save helpers by calling `EditorViewModel` methods from a
  new screen that owns a `viewModel()` instance — don’t copy the file-picker code.
- A new “pick/enter code” surface: copy the `CodeInputScreen` callback shape
  (`onAnalyze(code, fileName)`) rather than sharing its state.
