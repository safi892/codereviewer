# 20 — Function-level breakdown: research and design

[← Previous: New UI with API data](19-ui-with-api-data.md) · [Index](../README.md)

This chapter is a **research report, not an implementation guide**. It studies one feature idea end to end:

> After the user submits code and the model responds, the app shows a list of every function. Tapping a function shows **only that function's documentation, comments and code** — with its own diff and speed-up when optimization was run.

We use the 110-line student-records program from section 2 as the running example. No source files were changed while writing this chapter.

> **Implementation status (updated after this research):** the backend work was later committed as `285a2b3` and runs on the local server. The Android side is **partly implemented**: the payload is in `DocumentationPayload.kt`, the **Functions** tab exists in `FunctionsTab.kt`/`FunctionDetailView.kt` but is currently hidden (`SHOW_FUNCTIONS_TAB = false` in `DocumentationScreen.kt`), tappable function names are on (`SHOW_CALLABLE_CALLS = true`), and `FunctionModelsTest.kt` / `FunctionFallbackTest.kt` cover the parsing. For history rows, `FunctionFallback.kt` rebuilds the function list from the saved commented code, so those rows are not plain whole-file only; the backend still has no `functions` column (section 6). The optimize diff/badges/jump-to-line items in phases 2–3 are not built yet.

---

## 1. Headline finding: the backend work already existed (locally) at research time

While researching, uncommitted changes were found in the **separate backend repository** at `/Volumes/Data/saffi/fyp_backend`, sitting on top of committed commit `d329b89`. The status note above records that this work was later committed as `285a2b3`:

| File | Change |
|---|---|
| `app/services/function_extractor.py` (new, 238 lines) | `extract_analysis_functions()` and `extract_optimization_functions()` |
| `app/schemas/analyze.py` (+46) | `FunctionAnalysisItem`, `FunctionOptimizationItem`, `functions` field on both responses |
| `app/routers/analyze.py` (+22) | wires the extractor into `/analyze` and `/optimize`; adds `"functions"` to `response_model_include` |
| `tests/test_function_breakdown.py` (new) | 4 tests, **all passing** (41.76 s). One is `test_extract_analysis_functions_student_example` and asserts 9 functions — it was written against the example below. |
| `docs/ANDROID.md` (+70), `docs/API.md` (+41) | proposed Kotlin DTOs and JSON examples |

> **Historical gotcha (research time):** the code was not deployed then, and the live server's `/openapi.json` exposed only the older `AnalyzeResponse` fields. The status note above records the later commit, and the Android DTOs now parse `functions[]`. See section 6 for the gap that still remains in history.

So the answer to "do I need to implement this in the backend?" is: **it was already written at research time — it needed committing, deploying, and a client.**

---

## 2. The example used throughout

A 110-line C++ program with a `struct Student` and nine functions: `calculateTotal`, `calculateAverage`, `calculatePercentage`, `calculateGrade`, `inputMarks`, `computeResults`, `printReport`, `printClassSummary`, and `main`.

It was POSTed to the live `POST /analyze` endpoint without a token (no auth → no history write, so this is read-only with respect to user data):

```
http=200   time=155.83s   bytes=12414
global explanation: 525 chars
commented_code:     8237 chars
```

> **Beginner note:** 155 seconds for 110 lines is the model inference time. Any UI for this feature must assume multi-minute waits. The `functions` array costs nothing extra — it is computed locally from data the pipeline already has — but the surrounding UI still has to keep the user oriented.

---

## 3. What the backend actually produces

The new extractor uses tree-sitter, so each function has an exact source range. Running it on the real model response gives:

| Function | Lines | Length | Params | Returns |
|---|---|---|---|---|
| `calculateTotal` | 17–21 | 5 | 1 | `double` |
| `calculateAverage` | 23–26 | 4 | 2 | `double` |
| `calculatePercentage` | 28–31 | 4 | 2 | `double` |
| `calculateGrade` | 33–40 | 8 | 1 | `char` |
| `inputMarks` | 42–48 | 7 | 2 | `void` |
| `computeResults` | 50–56 | 7 | 2 | `void` |
| `printReport` | 58–66 | 9 | 1 | `void` |
| `printClassSummary` | 68–83 | 16 | 1 | `void` |
| `main` | 85–109 | 25 | 0 | `int` |

Each `FunctionAnalysisItem` carries:

```text
name, start_line, end_line,
code            — exact original source slice
commented_code  — that function's Doxygen block + code
documentation   — DocEntry: function, description, parameters, returns
explanation     — focused explanation (see quality warning below)
```

`FunctionOptimizationItem` carries:

```text
name, start_line, end_line,
original_code, optimized_code,
changed, verified, speedup, note,
diff — list of DiffRow(kind, old_line, new_line, text)
```

### 3.1 The comments are good

The model emits a Doxygen block above each function, and the extractor correctly captures it by parsing `commented_code` with its **own** AST. That is an important detail: because the slice comes from the commented code's own line numbers, the "line numbers shift when comments are inserted" problem does **not** apply here.

```text
calculateTotal → "Summary: Computes the sum of elements."
main           → "Summary: Main entry point of the program."
computeResults → "Summary: Combines results from s.marks.size, calculateTotal,
                   calculateAverage, calculatePercentage, calculateGrade."
```

### 3.2 The `explanation` field is the weak link

All nine functions fell back to rule-based text:

```text
calculateTotal → "Function 'calculateTotal' contains loops (depth 1)."
printReport    → "Function 'printReport' performs a computation."
inputMarks     → "Function 'inputMarks' contains loops (depth 1)."
```

Why: the code looks for sentences in the global explanation containing the function name (`\bcalculateTotal\b`). The real explanation says *"calculate total, average, percentage"* in prose, so nothing matches and it falls back to `DocEntry.description`.

```text
Purpose: Compute and display individual and class student results.
Input: Number of students, number of subjects, maximum marks per subject.
Output: Prints each student's name, total, average, percentage, and grade...
Algorithm: For each student, read marks, calculate total, average, percentage...
```

Even the Doxygen summaries are occasionally wrong (`printReport` → "Combines results from setprecision"), but they are substantially better than the fallback.

> **Design rule:** treat `commented_code`'s Doxygen block as the **primary** documentation. Show `documentation.parameters` / `returns` as structured metadata. Treat `explanation` as a secondary hint, and surface `needs_review`/`review_reasons` so the user knows when to distrust it.

---

## 4. Gap analysis: the Android app today

At research time the client had none of this. After the later partial implementation, the state is:

| Layer | Current state | What is still missing |
|---|---|---|
| `data/api/AnalyzeModels.kt` | `AnalyzeResponse.functions` exists; `DocEntry`, `DiffRow`, `FunctionAnalysisItem`, `FunctionOptimizationItem` exist | — |
| `data/api/AnalyzeModels.kt` | `HistoryEntry` has the four optimization fields | backend history still has no `functions` column (section 6) |
| `ui/screens/MainApp.kt` | one immutable `DocumentationPayload` is passed through `pendingDoc`, with `docOriginScreen` | — |
| `ui/screens/editor/EditorViewModel.kt` | keeps `lastAnalysisResponse` and `optimizationResult`; builds the payload via `DocumentationPayload.fromAnalysis` / `fromOptimization` | — |
| `ui/screens/documentation/DocumentationScreen.kt` | split into tab files; visible tabs are Overview / Explanation / Code; Functions tab exists but is hidden (`SHOW_FUNCTIONS_TAB = false`); tappable calls are on; Overview shows “What changed & why” and “Checks found” | per-function badges, jump-to-line, rendered diff view, and a visible quality banner in the main tabs |
| `ui/screens/history/HistoryViewModel.kt`, `data/local/HistoryStorage.kt` | cache includes the optimization fields; `FunctionFallback.kt` rebuilds functions from saved commented code | durable function persistence is backend-only; see section 6 |

Gson ignores unknown JSON fields, so adding `functions[]` to the backend was backward compatible with older APKs.

---

## 5. Functionality inventory

### P0 — without these the feature does not exist

- [ ] **DTOs and wire-through.** Add the four models, add `functions: List<...> = emptyList()` to both responses, and carry them `EditorViewModel → MainApp → DocumentationScreen`.
- [ ] **Function chip row.** `LazyRow` of chips `[All] [calculateTotal] … [main]`, "All" selected initially so the current behaviour is preserved. Keep the selection in `rememberSaveable` so rotation does not reset it.
- [ ] **Per-function pane.** For a selected function show: Doxygen block + code from `commented_code`, `documentation.parameters` / `returns` as structured metadata, and `explanation` as a secondary line.
- [ ] **Scope discipline.** Keep the existing Overview and Explanation tabs **global**; only the Code tab becomes function-aware. Mixing the two scopes is how this screen becomes confusing.
- [ ] **Graceful fallback.** `functions` is empty for old history rows and for any backend that has not been deployed. The whole-file view must remain the default.
- [ ] **Per-function copy.** "Copy this function" using `code`, alongside the existing copy-all.

### P1 — what makes it genuinely useful

- [ ] **Jump to the function in the editor.** `start_line` / `end_line` let Sora's `setSelection` / `jumpToLine` open `calculateGrade` at line 33. This connects the documentation view to the editor and is worth more than the read-only pane alone.
- [ ] **Per-function optimization view.** Show `changed`, `verified`, `speedup`, `note` and the unified `diff[]` (green added, red removed, muted context). Today the app shows one global ⚡ speed-up for the whole file — misleading when only one of nine functions was rewritten.
- [ ] **Quality banner.** Surface `needs_review` and `review_reasons` in the main tabs. The DTO and `DocumentationPayload` read them now, and `FunctionsTab` shows a banner when the tab is enabled; the visible tabs do not show them yet.
- [ ] **Fix the history gap** in section 6 — otherwise the feature only works in the minutes immediately after an analysis.
- [ ] **Search / filter chips** once a file has more than ~10 functions.

### P2 — polish

- [ ] **Progress UI** for the 155-second analyze call: pipeline stage or indeterminate indicator.
- [ ] **Accessibility:** chip `contentDescription`, `+`/`−` text markers next to diff colours, horizontally scrollable code panes.
- [ ] **Tap a function name in the editor** to open its documentation chip (needs Sora click events).
- [ ] **Sticky or collapsible chip row** so it does not eat vertical space on small phones.
- [ ] **State survival** for the selected chip across configuration changes.

---

## 6. The biggest gap: history has no functions

The backend's history table stores only:

```text
id, user_id, input_code, commented_code, explanation, source, created_at,
optimized_code, optimization_verified, speedup, optimization_note
```

There is **no** `functions` column. `record_history()` and `record_optimization()` do not write one, and `GET /analyze/history/{entry_id}` cannot return one.

Consequences:

| Path | Result |
|---|---|
| Analyse code, view result immediately | chips work |
| Tap the same analysis in History tomorrow | `functions = []` → no chips |
| Open an optimized item from History | 4 scalar fields, but no per-function diff |

Three ways to resolve it:

1. **Persist the function array** in a new JSON column and return it from both history endpoints (recommended — it makes the feature durable).
2. **Recompute on the client** — not viable; would require a C++ parser in Kotlin.
3. **Design history as "summary only"** and label it honestly in the UI.

Decide this before writing the DTO and cache code, because it changes both.

---

## 7. Risks in the backend implementation

| Risk | Detail |
|---|---|
| **Overload collision** | `commented_map[name] = …` and `docs_by_name[d.function] = d` are keyed by name only. Two overloads (`void f(int)`, `void f(double)`) collapse — the wrong comments and docs are shown. Your example has no overloads, so the tests do not catch this. Suggest keying by `name + signature`. |
| **Brittle name matching** | The `\bname\b` regex cannot connect "calculate total" in prose to `calculateTotal`, which is why all nine examples used the generic fallback. |
| **Payload growth** | 12.4 KB for 110 lines; the same code string appears in `commented_code`, each `functions[].code` and each `functions[].commented_code`. Check large files on metered connections. |
| **Skipped constructs** | `<anonymous>` is skipped, lambdas are not in `analysis.functions`. The "All" view still contains them, so the two views are not perfectly aligned. |
| **Deployment lag** | Local source ≠ live server. The Android work cannot be validated end to end until the backend is deployed. |

---

## 8. Recommended screen shape for the example

```text
┌─ Code Documentation ─ calculateGrade ─────────┐
│ [All] [calculateTotal] … [calculateGrade] ▸   │  ← horizontal chips
├────────────────────────────────────────────────┤
│ /** Function: calculateGrade                   │
│  * Summary: Assigns a letter grade...          │
│  * Inputs: double percentage                   │
│  * Returns: char                               │  ← from commented_code
│  */                                            │
│ char calculateGrade(double percentage) { … }   │
├────────────────────────────────────────────────┤
│ parameters: percentage    returns: char        │  ← from documentation
│ "Function 'calculateGrade' performs a          │
│  computation."            [needs review ⚠]    │  ← explanation (weak)
├────────────────────────────────────────────────┤
│ [Copy function] [Open in editor → L33]         │
└────────────────────────────────────────────────┘
```

For optimization, add a third segment — **Code / Changes / Diff** — where Changes shows `verified`, speed-up and `note`, and Diff renders `diff[]`.

---

## 9. Phased roadmap

| Phase | Scope | Depends on |
|---|---|---|
| **0** | Backend: commit and deploy the uncommitted function work; decide the history-persistence question | backend engineer |
| **1** | Android DTOs + payload refactor in `MainApp`; chips; per-function pane; fallback — **partly built**: payload, Functions tab (currently hidden by flag), reader, fallback | phase 0 |
| **2** | Optimize diff view; per-function badges; jump-to-line in Sora; quality banner | phase 1 |
| **3** | History persistence (backend) + Android cache; search; accessibility; progress UI | phase 2 |

Phase 1 alone delivers the feature described in the original request. Phase 2 is where it becomes genuinely useful. Phase 3 is where it becomes durable.

**Current state:** Phase 1 is built but the Functions tab is switched off; Phase 2 and 3 are open. Overview already renders the optimization changes summary and defect checks, but the per-function diff view, per-function badges, jump-to-line, and quality banner in the main tabs are still open. The client-side history fallback (`FunctionFallback.kt`) covers the common case without a backend column.

---

## 10. Open questions for the backend engineer

1. Will `functions` be persisted in history, or is it intentionally transient?
2. Can `commented_map` and `docs_by_name` be keyed by `name + signature` to fix overloads?
3. Can per-function `explanation` be generated explicitly instead of regex-matched from global prose? Right now it is the weakest field in the payload.
4. Are `review_reasons` guaranteed in the deployed contract? The Android DTO now parses them into `DocumentationPayload`; `FunctionsTab` renders them when the tab is enabled, and the visible tabs do not show them yet.
5. Should the duplicated code strings be trimmed to reduce payload size on large files?

---

## 11. How the findings in this chapter were verified

```bash
# Backend: does the deployed server expose the new field?
curl -s http://192.168.31.208:8000/openapi.json | jq \
  '.components.schemas.AnalyzeResponse.properties | keys'

# Backend: run the new tests without touching the dev DB
cd /Volumes/Data/saffi/fyp_backend
DB_PATH=/tmp/fncheck/t2.db uv run pytest tests/test_function_breakdown.py -v

# Backend: real model output for the example (no auth -> no history write)
curl -s -X POST http://192.168.31.208:8000/analyze \
  -H 'Content-Type: application/json' --data-binary @payload.json

# Tree-sitter function inventory for the same file
uv run python -c "
from app.services.analyzer import analyze_code
a = analyze_code(open('/tmp/fncheck/sample.cpp').read())
print(a.function_count, [(f.name, f.start_line, f.end_line) for f in a.functions])
"
```

Measured on the example: 9 functions, 155.83 s inference, 12,414-byte response.

---

[← Previous: New UI with API data](19-ui-with-api-data.md) · [Index](../README.md) · [Next: Design system & UI cookbook →](21-design-system-and-ui-cookbook.md)
