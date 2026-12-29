# Tappable function names in the code block

The Documentation screen renders the annotated C++ inside a read-only block whose
function names can be tapped to open that function's detail sheet. Those links are not
hand-placed: they are detected from the text by `buildCallableCode` in
`app/src/main/java/com/secure/codereviewer/ui/screens/documentation/CallableCode.kt`.

This note records what the detection does now, and exactly how to undo the last change
(only *calls* are linked, definitions are not).

---

## Where it is used

| File | Role |
|------|------|
| `CallableCode.kt` | `buildCallableCode(code, names)` → `AnnotatedString`; `codeMask`; `isDefinition`; `CallableCodeBlock` composable |
| `OverviewTab.kt` | Overview tab code card → `CallableCodeBlock(..., onCallClick = ...)` |
| `CodeTab.kt` | Code tab → `CallableCodeBlock(..., enableCalls, callableNames, onCallClick)` |
| `DocumentationScreen.kt` | computes `callableNames` from payload function lists; sets `enableCalls` for both annotated views |
| `DocumentationPayload.kt` | factories populate `analysisFunctions` / `optimizationFunctions`; `deriveFunctionsFromCommentedCode(...)` supplies the fallback |
| `app/src/test/.../CallableCodeTest.kt` | 13 JVM tests guarding the rules below |

Tap → `DocumentationScreen` looks the name up in `functions` and opens
`FunctionDetailSheet`. A name that is not in that list does nothing when tapped, so
false positives are harmless but look broken.

---

## Current rules (what gets underlined)

A name from `names` is linked only when **all** of these hold:

1. It is followed by `(` — `\b(name1|name2|...)\s*\(`. Prose like
   `Function: calculateTotal` is not matched.
2. It is real code, not a comment or string literal. That is decided by `codeMask`,
   a small scanner that returns one boolean per character (`false` inside `//`, `/* */`,
   `"..."`, `'...'`, `R"(...)"`). C++ comments and strings nest awkwardly, hence a
   scanner and not another regex.
3. It is a **call**, not the function's own definition. This is `isDefinition`:

   - walk from the matched `(` to its matching `)` — nesting is counted, and only
     characters the mask marks as code are considered, so `)` inside a comment or a
     string cannot end the argument list early;
   - skip whitespace (newlines included) and any of `const`, `noexcept`, `override`,
     `final`;
   - if the next real character is `{`, it is a definition → no link;
   - if it is `;`, `)`, `,`, an operator, or the text ends → it is a call → link.

So this is linked:

```cpp
int main() {
    std::cout << add(2, 3) << std::endl;   // add(...) is a call
}
```

and this is **not**:

```cpp
int add(int a, int b) {                    // definition, no link
    return a + b;
}
```

---

## How it works, end to end

```
backend result / shared code
  -> analyze + commented code arrives
  -> DocumentationPayload: analysisFunctions = deriveFunctionsFromCommentedCode(commentedCode)
       (parses the Doxygen "Function: <name>" blocks; fallback when server sends no functions)
  -> DocumentationScreen: callableNames = (analysisFunctions + optimizationFunctions).map { name }.toSet()
  -> OverviewTab / CodeTab: if (enableCalls && callableNames.isNotEmpty())
         CallableCodeBlock(code, callableNames, onCallClick)   else plain Text(...)
  -> buildCallableCode(code, names): underline matches that pass rules 1-3 above
  -> user taps an underlined name
       ClickableText.onClick(offset)
       -> getStringAnnotations(CALL_TAG, offset) -> onCallClick(name)
       -> DocumentationScreen: callPopupName = name
       -> look name up in payload.analysisFunctions -> FunctionDetailSheet(name's docs)
```

Worked example (the screenshot this feature was changed for):

```cpp
bool isEven(int n) {                 // rule 3: "(" ... ")" then "{"  -> DEFINITION, plain text
    return n % 2 == 0;
}
int findMax(std::vector<int> numbers) {   // DEFINITION -> plain text
    ...
}
int main() {                         // DEFINITION -> plain text
    if (isEven(findMax(v))) { ... }  // CALLS -> blue + underlined + tappable
    greet("hi");                     // CALL -> blue + underlined + tappable
}
```

The three pieces inside `CallableCode.kt`, in order:

1. **`codeMask(code)`** — one `BooleanArray` the same length as the code. `true` = real
   code, `false` = inside `//...`, `/*...*/`, `"..."`, `'...'`, `R"(...)"`. Written as a
   scanner (not regex) because of escaped quotes (`\"`) and raw strings. It exists
   because the backend *adds* Doxygen comments everywhere, so a name will happily appear
   in prose — none of those may be linked.
2. **`buildCallableCode(code, names)`** — the only public logic. Builds
   `\b(name1|name2|...)\s*\(` (names regex-escaped), keeps matches where `mask[start]`
   is true and `isDefinition(...)` is false, then for each match annotates **only the
   identifier** (not the `(`) with tag `CALL_TAG = "function_call"` and style
   `CppThemePrimary` + underline. Empty `names` or no matches → returns the code as a
   plain `AnnotatedString`, so history rows / old server payloads look exactly as before.
3. **`isDefinition(code, mask, match)`** — pure text check, no C++ parser (see rule 3
   above). Starts at depth 1 after the matched `(`, walks to the matching `)` counting
   nested parens but ignoring masked chars, then skips whitespace/comments and the tail
   words in `DEFINITION_TAIL_WORDS` (`const`, `noexcept`, `override`, `final`). Next real
   char `{` → definition; anything else → call.

Rendering/click (`CallableCodeBlock`): a `ClickableText` in monospace 12.5sp inside the
same surface/padding as the plain `Text` it replaces, horizontally scrollable. On click,
`getStringAnnotations(CALL_TAG, start = offset, end = offset)` returns the tapped name;
no annotation at that offset → nothing happens. The tappable code is remembered
(`remember(code, names)`), so it only recomputes when the code or dictionary changes.

Note how `DocumentationScreen` sets `enableCalls`:

```kotlin
val isShowingCommentedCode = SHOW_CALLABLE_CALLS &&
    activeCode.isNotBlank() &&
    (activeCode == commentedCode || activeCode == optimizedCode)
```

Links are active on **both** annotated views: the original commented code and the
optimized rewrite. `SHOW_CALLABLE_CALLS = true`; setting it to `false`, or having no
function names for the shown text, falls back to the plain `Text` block (`else` branch
in both tabs).

---

## Why it changed

The definition used to be linked as well (it also contains `(`). On the Overview tab that
made the first line of every function — the `bool isEven(int n) {` line right under its
Doxygen comment — the loudest blue text on the screen, which reads as if the function is
"called" there. The feature is a call navigator, so definitions were excluded.

---

## How to implement it again on ALL function names

Two cases: (A) you only want definitions underlined again — one line; (B) the whole
feature was deleted and you are rebuilding it — the steps below recreate it exactly.

### A. Quick restore: underline definitions too (old behaviour)

In `buildCallableCode` (`CallableCode.kt` lines 48-53), delete the definition filter:

```kotlin
// BEFORE (calls only)
val matches = pattern.findAll(code)
    .filter { match -> mask[match.range.first] }
    // Definition sites are not linked. To restore the old behaviour (where
    // the declaration was tappable too), delete the next line.
    .filterNot { match -> isDefinition(code, mask, match) }
    .toList()

// AFTER (all function names: calls AND definitions)
val matches = pattern.findAll(code)
    .filter { match -> mask[match.range.first] }
    .toList()
```

That's the whole code change. `isDefinition` / `DEFINITION_TAIL_WORDS` become unused —
Kotlin only warns, so you may leave them or delete both. No other file changes: the
blue+underline style, `CALL_TAG` annotation and click handling are shared.

Then fix the two tests that assert the new behaviour (`CallableCodeTest.kt`):

1. ``the declaration site is not annotated`` → rename/assert the old expectation:
   ```kotlin
   assertEquals(listOf("calculateTotal"), tags(code, "calculateTotal"))
   ```
2. ``all nine functions of the sample program are found at their calls`` → put
   `"computeResults",` back as the first expected entry (definition line matches again).

Verify:

```bash
cd /Volumes/Data/saffi/codeReviewer
./gradlew :app:testDebugUnitTest --tests "com.secure.codereviewer.ui.screens.documentation.CallableCodeTest"
./gradlew :app:installDebug   # then open Documentation on the emulator; definition lines
                              # like `bool isEven(int n) {` are blue/underlined again
```

### B. Rebuild from scratch (feature deleted)

1. **Get the names.** Ensure the payload carries function names: server
   `functions[]` → `payload.analysisFunctions`, or parse them from the Doxygen blocks
   with `deriveFunctionsFromCommentedCode(commentedCode)` in `data/api/FunctionFallback.kt`
   (already wired into `DocumentationPayload` for analyze/history/share paths).
2. **Create `CallableCode.kt`** in `ui/screens/documentation/` with three things:
   - `CALL_TAG = "function_call"` constant;
   - `buildCallableCode(code, names): AnnotatedString` — regex `\b(names...)\s*\(`,
     `codeMask` filter, annotate identifier only with `CALL_TAG` + primary/underline
     style (full current source is that file in git history — `git log --follow` it);
   - `CallableCodeBlock(code, names, onCallClick)` — `ClickableText`, tap →
     `getStringAnnotations(CALL_TAG, offset, offset)` → `onCallClick(name)`.
   Add `codeMask` always (comments/strings must never link). Add `isDefinition` +
   the `.filterNot { isDefinition(...) }` line **only if** you want calls-only;
   omit both to get all-names behaviour from the start.
3. **Compute the dictionary** in `DocumentationScreen`:
   ```kotlin
   val callableNames = remember(payload) {
       (payload.analysisFunctions.map { it.name } +
           payload.optimizationFunctions.map { it.name }).toSet()
   }
   var callPopupName by remember { mutableStateOf<String?>(null) }
   ```
4. **Wire the tabs** (`OverviewTab.kt`, `CodeTab.kt`): replace the plain code `Text`
   with `if (enableCalls && callableNames.isNotEmpty()) CallableCodeBlock(code,
   callableNames, onCallClick) else Text(...)`, pass `enableCalls` /
   `callableNames` / `onCallClick = { callPopupName = it }` from `DocumentationScreen`.
5. **Open the sheet on tap**: look `callPopupName` up in `payload.analysisFunctions`
   and show `FunctionDetailSheet` for it (existing code in `DocumentationScreen`).
6. **Add the tests**: copy `CallableCodeTest.kt` — cover call hit, definition
   (per your chosen mode), comment/string/raw-string exclusion, unknown name,
   empty dictionary. Run the Gradle command in section A.
7. **Check visually** on the emulator (`adb -s emulator-5554`): commented code shows
   blue names, tapping one opens the function sheet, optimized view stays plain.

To switch modes any time after building: calls-only = add the `.filterNot` line +
`isDefinition`; all-names = delete that line. Nothing else differs.

---

## Tests

```bash
cd /Volumes/Data/saffi/codeReviewer
./gradlew :app:testDebugUnitTest --tests "com.secure.codereviewer.ui.screens.documentation.CallableCodeTest"
```

| Test | Asserts |
|------|---------|
| `a call to a known function is annotated` | basic hit |
| `the declaration site is not annotated` | the change described here (old assertion kept commented) |
| `a definition followed by const or a newline is not annotated` | `int size() const {`, and `{` on the next line |
| `two occurrences produce two annotations` | repeated calls |
| `a name without a parenthesis is not annotated` | prose is ignored |
| `a name in a line comment is not annotated` | `codeMask` |
| `a name in a block comment is not annotated` | `codeMask` |
| `a name in a string literal is not annotated` | `codeMask` |
| `a name in a raw string is not annotated` | `codeMask` |
| `an escaped quote does not end the string early` | mask edge case |
| `unknown names are left alone` | names not in the dictionary |
| `an empty dictionary renders the original text unchanged` | plain code path |
| `all nine functions of the sample program are found at their calls` | definition skipped, 7 call sites linked |

---

## Known limits

- A bare prototype (`int add(int, int);` followed by `;`) still looks like a call. The
  backend never prints prototypes, so this is not handled.
- A call used as a constructor in a member-init list (`Foo(int x) : bar(x) {`) is a
  definition in C++ terms, but `:` follows the `)` so it is treated as a call. Only
  matters for classes named in `names`, which does not happen.
- Links are decided per text block, before rendering; a function whose name appears only
  in a comment gets no link on that line. That is intended (comments are prose).
