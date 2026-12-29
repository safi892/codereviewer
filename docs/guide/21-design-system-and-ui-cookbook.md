# 21 — Design system & UI cookbook

[← Previous: Function-level breakdown research](20-function-level-breakdown-research.md) · [Index](../README.md) · [Next: Screen anatomy atlas →](22-screen-anatomy-atlas.md)

Chapter 11 introduced the colours and the handful of shared components. This chapter is the **reference manual**: every token, every text style, the spacing/radius scale, the component catalogue with real signatures, and recipes for the UI states you will build again and again.

Use it when you are about to write a new composable. If the answer is already here, copy the pattern instead of inventing a new one — that is what keeps the app looking like one product.

---

## 1. The three layers

```
┌─────────────────────────────────────────────┐
│ 1. Tokens      ui/theme/Color.kt, Type.kt    │  raw values: #2563EB, 16.sp
├─────────────────────────────────────────────┤
│ 2. Theme       ui/theme/Theme.kt             │  maps tokens into MaterialTheme
├─────────────────────────────────────────────┤
│ 3. Components  ui/components, screens        │  composables consume the theme
└─────────────────────────────────────────────┘
```

**Beginner note:** “design token” just means a named value. `CppThemePrimary` is easier to change in one place than sixteen copies of `Color(0xFF2563EB)`.

The project actually has **two ways** to reach the same palette:

```kotlin
MaterialTheme.colorScheme.primary   // Material-mapped token
CppThemePrimary                     // raw token imported from ui/theme/Color.kt
```

Both resolve to the same blue in the light scheme, but they are not interchangeable in principle:

- Prefer `MaterialTheme.colorScheme.*` inside **new** code, because Material components read the same values automatically.
- Use `CppTheme*` when the token has **no** Material slot (for example `CppThemeTextTertiary`, `CppThemeEditorDark`, `CppThemeSuccessSubtle`).
- Never hard-code a hex value in a screen. The only existing exceptions are the Dashboard gradient literals and `Color.White` on coloured surfaces; treat those as legacy.

---

## 2. Colour tokens

**File:** `ui/theme/Color.kt`

### Surfaces

| Token | Value | Tailwind family | Used for |
|---|---|---|---|
| `CppThemeBackground` | `#F8FAFC` | slate-50 | Scaffold background |
| `CppThemeSurface` | `#FFFFFF` | white | Cards, app bars, bottom bars |
| `CppThemeSurfaceMuted` | `#F1F5F9` | slate-100 | Code blocks, neutral containers |
| `CppThemeEditorDark` | `#0F172A` | slate-900 | Editor canvas, dark code surfaces |

### Brand

| Token | Value | Used for |
|---|---|---|
| `CppThemePrimary` | `#2563EB` | Primary buttons, links, selected tabs |
| `CppThemePrimaryHover` | `#1D4ED8` | Mapped to `secondary`; gradient partner |
| `CppThemePrimarySubtle` | `#EFF6FF` | Selected chip backgrounds, icon tiles |
| `CppThemeSecondary` | `#64748B` | Mapped to `tertiary`; muted gradient end |
| `CppThemeDivider` | `#E2E8F0` | Borders, separators, outlines |

### Text

| Token | Value | Contrast on white | Use |
|---|---|---|---|
| `CppThemeTextPrimary` | `#0F172A` | ~17:1 | Headings and body |
| `CppThemeTextSecondary` | `#475569` | ~7.5:1 | Subtitles, descriptions |
| `CppThemeTextTertiary` | `#94A3B8` | ~2.5:1 | Hints, timestamps, disabled |

### Status

| Token | Value | Subtle partner | Meaning in this app |
|---|---|---|---|
| `CppThemeSuccess` | `#059669` | `#ECFDF5` | Verified optimization, saved file |
| `CppThemeError` | `#DC2626` | `#FEF2F2` | Failed request, destructive action |
| `CppThemeWarning` | `#D97706` | `#FFFBEB` | Unsaved file, “human review suggested” |

**Gotcha:** `CppThemeTextTertiary` fails WCAG AA for normal text (4.5:1). It is acceptable for **decorative** metadata such as a line-range hint, but never put required instructions or error text in it.

### Material mapping

`Theme.kt` maps the tokens once:

```kotlin
private val LightColorScheme = lightColorScheme(
    primary = CppThemePrimary,
    secondary = CppThemePrimaryHover,
    tertiary = CppThemeSecondary,
    background = CppThemeBackground,
    surface = CppThemeSurface,
    surfaceVariant = CppThemeSurfaceMuted,
    onPrimary = CppThemeSurface,
    onSecondary = CppThemeSurface,
    onSurface = CppThemeTextPrimary,
    onBackground = CppThemeTextPrimary,
    onSurfaceVariant = CppThemeTextSecondary,
    outline = CppThemeDivider,
    error = CppThemeError
)
```

Two deliberate limitations:

```kotlin
private val DarkColorScheme = LightColorScheme   // dark mode is not implemented
```

- `CodeReviewerTheme(dynamicColor = false)` by default, so the brand palette is stable across devices. Dynamic colour would replace it with the wallpaper palette.
- The status bar is forced to the background colour with light icons; there is no edge-to-edge implementation.

### Adding a colour token

1. Add the constant to `Color.kt` with a comment naming its family.
2. If Material components should use it, map it in `LightColorScheme`.
3. Use the token — do not copy the hex.

```kotlin
// Color.kt
val CppThemeInfo = Color(0xFF0284C7)        // Sky 600

// Theme.kt
tertiary = CppThemeInfo
```

---

## 3. Typography

**File:** `ui/theme/Type.kt`

Only seven Material styles are overridden; the rest keep Material 3 defaults.

| Style | Size / line height | Weight | Spacing | Typical use |
|---|---|---|---|---|
| `headlineLarge` | 32 / 40 sp | Bold | 0 | Splash wordmark (legacy) |
| `headlineMedium` | 28 / 36 sp | Bold | 0 | Splash title, hero cards |
| `titleLarge` | 22 / 28 sp | Bold | 0 | Screen titles, sheet headers |
| `titleMedium` | 16 / 24 sp | SemiBold | 0.15 | Card titles, section headers |
| `bodyLarge` | 16 / 24 sp | Normal | 0.5 | Settings rows, long-form text |
| `bodyMedium` | 14 / 20 sp | Normal | 0.25 | Default body, buttons |
| `labelSmall` | 11 / 16 sp | Medium | 0.5 | Badges, metadata, tab captions |

Styles **not** overridden (`headlineSmall`, `titleSmall`, `bodySmall`, `labelMedium`, `labelLarge`) come from Material defaults and are used heavily. Do not assume their sizes from this table.

### Code text is its own style

The app never uses a Material style for source code. Every code surface repeats the same recipe:

```kotlin
Text(
    text = code,
    color = CppThemeTextPrimary,          // on light surfaces
    fontFamily = FontFamily.Monospace,
    fontSize = 12.sp,                     // 12.5.sp in some tabs
    lineHeight = 19.sp,                   // 20.sp in some tabs
    modifier = Modifier
        .padding(14.dp)
        .horizontalScroll(rememberScrollState())
)
```

Rules that matter:

- `FontFamily.Monospace` is the only guaranteed alignment for C++.
- Always wrap the text in `horizontalScroll`; long lines must not be soft-wrapped or indentation becomes meaningless.
- 12–12.5 sp with 19–20 sp line height is the established range. Pick one and stay consistent inside a screen.

**Gotcha:** the live Documentation code tabs use `CppThemeSurfaceMuted` (light). The old `HistoryInspectionSheet` (dead code, never called) used `CppThemeEditorDark`. A new code surface should ask “documentation style or IDE style?” before choosing.

---

## 4. Spacing, radius and elevation

There are no `Spacing` constants; the scale is a convention you can read from the code.

### Spacing scale

| Step | Where it shows up |
|---:|---|
| 2–4 dp | Icon-to-text gaps, tiny separators |
| 6 dp | Badge vertical padding, dot-to-label |
| 8 dp | Chip gaps, button icon gap, section title padding |
| 10 dp | Row gaps in button pairs, title-to-content |
| 12 dp | Screen padding, vertical stacks in cards |
| 14 dp | Code padding, list row vertical padding |
| 16 dp | Card padding, column gaps |
| 18–20 dp | Large card padding, screen horizontal padding |
| 24 dp | Dashboard section gaps, sheet padding |
| 28–32 dp | Hero spacing, bottom breathing room |

### Corner radii

| Radius | Used by |
|---:|---|
| 6 dp | Small badges |
| 8–10 dp | Inputs, chips, summary rows, primary buttons |
| 12 dp | Standard cards, code blocks, sheet tabs |
| 16 dp | Upload card, bottom action buttons |
| 20 dp | Settings cards |
| 24 dp | Stat and action cards |
| 28 dp | Welcome and recent-activity cards |
| 50% | Avatars, circular icon tiles |

### Heights

| Height | Component |
|---:|---|
| 32 dp | Small outlined button (“Open in editor”) |
| 40 dp | Secondary button inside a card |
| 48 dp | Standard full-width button |
| 50 dp | Documentation footer button, editor action buttons |
| 56 dp | Auth buttons, destructive Logout button |
| 110 dp | `StatCard` |
| 150 dp | `ActionCard` |

### Elevation

The style is mostly **flat with borders**:

```kotlin
border = BorderStroke(1.dp, CppThemeDivider)
elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
```

Exceptions: `ActionCard` (4 dp), `WelcomeCard` (8 dp), `RecentActivityCard` (2 dp). Prefer a 1 dp border over a shadow for new work; it matches the developer-tool feel and stays crisp in light mode.

---

## 5. Component catalogue

### 5.1 Shared components (`ui/components/SharedComponents.kt`)

These are general-purpose and already used by more than one screen.

#### `SectionTitle`

```kotlin
@Composable
fun SectionTitle(title: String)
```

Bold `titleMedium`, 8 dp vertical padding. Use for a group heading inside a scrolling column (Dashboard).

#### `StatCard`

```kotlin
@Composable
fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
)
```

110 dp tall, 24 dp radius, icon in a tinted tile, label + large value. Use inside a `Row` with `Modifier.weight(1f)`.

#### `ActionCard`

```kotlin
@Composable
fun ActionCard(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    gradientColors: List<Color> = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary
    )
)
```

150 dp tall, gradient background, white icon and title. Use for primary navigation choices (Analyze / Editor). Limit to two per row.

#### `FeatureBadge`

```kotlin
@Composable
fun FeatureBadge(icon: ImageVector, label: String)
```

Pill with a 10% primary background. Use for marketing-style feature tags on Welcome.

#### `UploadCard`

```kotlin
@Composable
fun UploadCard(onBrowse: () -> Unit)
```

Upload prompt with a “Browse Files” button and a decorative file tile. It owns no state; the caller supplies the file-picker action.

#### `DashboardLinkCard`

```kotlin
@Composable
fun DashboardLinkCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    iconBackground: Color,
    onClick: () -> Unit
)
```

Quiet full-width entry row (16 dp radius, 40 dp icon chip). Used by Dashboard Library cards (Favourites, Shared with me/by me, Coding Quizzes).

#### `AnalysisHistoryItem`

```kotlin
@Composable
fun AnalysisHistoryItem(
    name: String,
    date: String,
    status: String,
    statusColor: Color,
    onClick: () -> Unit,
    onShare: (() -> Unit)? = null
)
```

One history row: code tile, title, metadata line, status pill, chevron. Used by `HistoryScreen` inside a `LazyColumn`.

#### `WelcomeCard`

```kotlin
@Composable
fun WelcomeCard()
```

Static greeting card with a gradient and an analytics icon. It currently hard-codes “Good Morning,” — a candidate for a `greeting` parameter.

#### `RecentActivityCard`

```kotlin
@Composable
fun RecentActivityCard(onClick: () -> Unit)
```

Static “main_engine.cpp” preview with fake bug/warning/debt metrics. **Gotcha:** the numbers are hard-coded; this is demo UI, not real data.

### 5.2 Documentation atoms (`ui/screens/documentation/`)

These are `internal` to the documentation package but reused across its tabs.

| Composable | File | Purpose |
|---|---|---|
| `DocCopyButton(text, label)` | `DocumentationCommon.kt` | Copy to clipboard + toast |
| `DiffLine(row)` | `DocumentationCommon.kt` | One unified-diff line with `+`/`−` marker |
| `CallableHint(visible, hasFunctions)` | `DocumentationCommon.kt` | Explains that underlined calls are tappable |
| `FunctionBadge(text, background, foreground)` (private) | `FunctionDetailView.kt` | Small status pill inside a function |
| `FunctionSectionTitle(title, …)` (private) | `FunctionDetailView.kt` | Section header with an optional action |
| `FunctionDetailView(...)` | `FunctionDetailView.kt` | Full page for one function |

The diff row is a good example of **shape + colour + text** encoding, so colour is never the only signal:

```kotlin
val marker = when (row.kind) {
    "added" -> "+"
    "removed" -> "−"
    else -> " "
}
```

### 5.3 App chrome

#### `AppBottomNavigation`

```kotlin
@Composable
fun AppBottomNavigation(
    currentScreen: Screen,
    onScreenChange: (Screen) -> Unit
)
```

A Material 3 `NavigationBar` with four destinations. Selected items use the primary colour and a 10% indicator. It is rendered by `CodeReviewerApp`, not by individual screens, and only for Dashboard / History / Editor / Settings.

#### `LabeledTopBarAction`

Private to `EditorScreen`. An icon **plus** a caption, because five bare icons in a row were ambiguous.

---

## 6. Layout recipes

### 6.1 A screen shell

Every full screen follows the same skeleton:

```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SomeScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Title") }) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // content
        }
    }
}
```

Order matters: **Scaffold padding first**, then size, then scroll, then visual padding. Reversing the last two cut off the bottom content in earlier versions.

### 6.2 Card

```kotlin
Surface(
    color = CppThemeSurface,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, CppThemeDivider),
    modifier = Modifier.fillMaxWidth()
) {
    Column(Modifier.padding(16.dp)) { /* ... */ }
}
```

Use `Surface` (not `Card`) when you need a border and no elevation. Use `Card(onClick = ...)` when the whole card is tappable and you want Material's ripple/role semantics.

### 6.3 Tappable row

```kotlin
Surface(
    onClick = onClick,
    color = CppThemeSurface,
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, CppThemeDivider),
    modifier = Modifier.fillMaxWidth()
) {
    Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, modifier = Modifier.weight(1f), maxLines = 1)
        Icon(Icons.Default.ChevronRight, contentDescription = null)
    }
}
```

`Surface(onClick = ...)` gives the ripple, minimum touch target and accessibility role for free. Prefer it over `Modifier.clickable` for cards and rows.

### 6.4 Two-button row

```kotlin
Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp)
) {
    OutlinedButton(onClick = onSecondary, modifier = Modifier.weight(1f)) { Text("Optimize") }
    Button(onClick = onPrimary, modifier = Modifier.weight(1.5f)) { Text("Analyze") }
}
```

Use weights rather than fixed widths so larger fonts do not clip. `contentPadding` must be reduced when the label is long (the editor’s Optimize button does this).

### 6.5 Code surface

```kotlin
Surface(
    color = CppThemeSurfaceMuted,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, CppThemeDivider),
    modifier = Modifier.fillMaxWidth()
) {
    Text(
        text = code,
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        lineHeight = 19.sp,
        modifier = Modifier
            .padding(14.dp)
            .horizontalScroll(rememberScrollState())
    )
}
```

### 6.6 Badge

```kotlin
Surface(color = background, shape = RoundedCornerShape(6.dp)) {
    Text(
        text = label,
        color = foreground,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
    )
}
```

Foreground/background must come from the same status family (`Success` + `SuccessSubtle`, etc.). Never mix an error foreground with a success background.

---

## 7. The four data states

Every async screen needs these. Copy the structure, not the exact strings.

### Loading

```kotlin
Box(Modifier.fillMaxWidth().padding(vertical = 60.dp), contentAlignment = Alignment.Center) {
    CircularProgressIndicator(color = CppThemePrimary, strokeWidth = 2.dp)
}
```

Show it only when there is no cached content; otherwise keep the old list visible and put a small spinner in the app bar.

### Empty

```kotlin
Column(
    modifier = Modifier.fillMaxWidth().padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    Text("No reviews yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Text("Analyze code to save history.", style = MaterialTheme.typography.bodySmall, color = CppThemeTextSecondary)
}
```

Distinguish “nothing exists” from “nothing matches the search”. History does this with two different strings.

### Error

```kotlin
Column(
    modifier = Modifier.fillMaxWidth().padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp)
) {
    Text("Unable to load history", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Text(error, style = MaterialTheme.typography.bodySmall, color = CppThemeTextSecondary)
    OutlinedButton(onClick = onRetry) { Text("Retry") }
}
```

Always give the user an action. A dead-end error screen is a bug.

### Content

Render the list. When refreshing with content already visible, do not replace it with a spinner; show a small progress indicator and keep the rows.

---

## 8. Tabs

Two patterns exist for a reason.

### Fixed tabs

`TabRow` divides the width equally. Use it when there are **2–3 short labels** (Quiz list: Assigned / Created; Editor results sheet tabs). The old History inspection sheet (dead code) also used `TabRow`.

### Scrollable tabs

`ScrollableTabRow` gives each label its intrinsic width. Use it when labels are longer or there are four or more (Documentation: Overview / Explanation / Code now; the Functions tab is implemented but hidden by `SHOW_FUNCTIONS_TAB = false`, which would make four).

```kotlin
ScrollableTabRow(
    selectedTabIndex = selectedTabIndex,
    containerColor = CppThemeSurface,
    contentColor = CppThemePrimary,
    edgePadding = 12.dp,
    indicator = { positions ->
        TabRowDefaults.SecondaryIndicator(
            Modifier.tabIndicatorOffset(positions[selectedTabIndex]),
            color = CppThemePrimary,
            height = 2.5.dp
        )
    },
    divider = { Divider(color = CppThemeDivider) }
) {
    tabs.forEachIndexed { index, label ->
        Tab(
            selected = selectedTabIndex == index,
            onClick = { selectedTabIndex = index },
            text = {
                Text(
                    label,
                    maxLines = 1,
                    softWrap = false,
                    fontWeight = if (selectedTabIndex == index) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        )
    }
}
```

**Gotcha:** without `maxLines = 1` and `softWrap = false`, a fixed `TabRow` breaks “Explanation” into “Explanati / on” on a 360 dp phone. That is exactly why Documentation switched.

---

## 9. Bottom sheet pattern

Live bottom sheets: the Editor results sheet (`ResultsInspectionSheet`), the call popup (`FunctionDetailSheet`), and the share history dialog (`ShareHistoryDialog`). The old `HistoryInspectionSheet` is dead code. They follow the same shape:

```kotlin
ModalBottomSheet(onDismissRequest = onClose) {
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.88f)
            .padding(bottom = 20.dp)
    ) {
        Row(/* title + close button */)
        TabRow(/* tabs */)
        Box(Modifier.weight(1f)) { /* scrollable content */ }
        // optional sticky action
    }
}
```

Rules:

- Cap the height (`0.88f`) so the sheet never covers the status bar.
- Give the sheet a real title and a close button; do not rely on swipe-to-dismiss alone.
- The action button stays at the bottom, outside the scroll container.

---

## 10. Motion and feedback

There is almost no explicit animation. State changes are instant, which is acceptable for a developer tool.

Safe additions, if you want polish:

```kotlin
AnimatedVisibility(
    visible = error != null,
    enter = fadeIn() + expandVertically(),
    exit = fadeOut() + shrinkVertically()
) {
    ErrorBanner(error)
}
```

```kotlin
Row(Modifier.animateContentSize()) { /* expanding row */ }
```

Avoid animating the editor canvas or large code blocks; repainting monospace text every frame is expensive.

Feedback channels already in use:

| Event | Channel |
|---|---|
| Copy succeeded | `Toast` |
| Analysis error | `Toast` (editor), inline banner (history) |
| Destructive action | Red `Button` with spinner |
| Long operation | Button label changes + `CircularProgressIndicator` inside the button |

---

## 11. Accessibility audit

What is already good:

- Most decorative icons pass `contentDescription = null` (correct — they add no meaning).
- Interactive icons have descriptions (“Back”, “Refresh”, “Close”, “Logout”).
- Diff rows use a text marker, not colour alone.
- Touch targets mostly come from Material components (48 dp minimum).

Known gaps and their fixes:

| Gap | Where | Fix |
|---|---|---|
| `CppThemeTextTertiary` on white (~2.5:1) | Timestamps, hints | Use `CppThemeTextSecondary`, or reserve tertiary for non-essential text |
| Hard-coded 11–12 sp labels | Badges, tab captions | Allow font scaling; use `maxLines` + ellipsis instead of fixed heights |
| Fixed 110/150 dp cards | Dashboard | `heightIn(min = ...)` so text can grow |
| `Toast` for analysis errors | Editor | Move to a persistent inline banner for screen-reader users |
| No `semantics` grouping | History rows | Wrap row in `Modifier.semantics(mergeDescendants = true)` |
| Unused `onLoginClick` callback | Welcome | Remove the parameter or add a visible secondary Login action |

**Beginner note:** TalkBack reads a `Text` inside a clickable `Surface` as one node only if you merge semantics. Otherwise it may announce the title and the subtitle as separate, unlabelled items.

Test checklist:

- Font size set to 200% in system settings — no clipped labels.
- TalkBack on — every interactive element announces an action.
- Landscape — scroll containers still reach the bottom button.
- RTL locale — icons that imply direction (chevrons, back arrows) should be auto-mirrored (`Icons.AutoMirrored.*`).

---

## 12. UI consistency rules

1. One primary action per screen.
2. New colours go in `Color.kt`; no hex in screens.
3. New reusable components go in `ui/components/`; package-local ones stay `internal` in their package.
4. Cards use 12 dp radius unless they are a hero (24–28 dp).
5. Use `Surface(border = ...)` for static cards, `Card(onClick = ...)` for tappable cards.
6. Buttons are 48–56 dp tall; small inline actions are 32–40 dp.
7. Code is always monospace + horizontal scroll.
8. Every async area has loading, empty, error and content states.
9. Tab labels are one line; long labels mean scrollable tabs.
10. No new font family or icon set without a design reason.

---

## 13. Design review checklist

- [ ] Colours come from tokens, not literals.
- [ ] Text uses a Material style or the documented code style.
- [ ] Spacing matches the 4/8/12/16/20/24 scale.
- [ ] Corner radius matches the component class (badge 6, input 8–12, card 12, hero 24–28).
- [ ] Borders are used instead of shadows, unless it is a hero card.
- [ ] All four data states exist.
- [ ] Errors have a retry action.
- [ ] Long labels have `maxLines` + `TextOverflow.Ellipsis`.
- [ ] Decorative icons are `contentDescription = null`; actions have a label.
- [ ] Layout survives 200% font scale and landscape.
- [ ] No hard-coded screen size, height or width that clips text.

---

## 14. Exercises

1. **Add an info token.** Create `CppThemeInfo` / `CppThemeInfoSubtle`, map one to `tertiary`, and use it for a “cached result” badge in History.
2. **Extract a component.** History’s empty state and the Functions empty state are similar. Extract `EmptyStateCard(title, message, actionLabel, onAction)` into `ui/components/`.
3. **Fix contrast.** Replace every `CppThemeTextTertiary` used for meaningful text, then list which ones you deliberately kept.
4. **Make History rows accessible.** Merge row semantics and give the status pill a content description such as “Verified”.
5. **Replace a fixed tab row.** Convert the Editor results sheet’s tabs to `ScrollableTabRow` and confirm labels do not truncate at 200% font scale.

---

[← Previous: Function-level breakdown research](20-function-level-breakdown-research.md) · [Index](../README.md) · [Next: Screen anatomy atlas →](22-screen-anatomy-atlas.md)
