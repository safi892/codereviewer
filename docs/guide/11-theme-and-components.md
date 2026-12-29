# 11 — Theme & UI components

[← Previous: State, coroutines & performance](10-state-and-concurrency.md) · [Index](../README.md) · [Next: Build, run & debug →](12-run-and-debug.md)

CppLens has a deliberate visual identity: a crisp slate/blue light theme with a dark code surface, generous corner radii, and card-based layouts. This chapter documents the design tokens and the reusable pieces so you can extend the UI without inventing a second style.

---

## 1. Colours

**File:** `ui/theme/Color.kt`

| Token | Hex | Use |
|---|---|---|
| `CppThemeBackground` | `#F8FAFC` | Screen background (slate-50) |
| `CppThemeSurface` | `#FFFFFF` | Cards, bars |
| `CppThemeSurfaceMuted` | `#F1F5F9` | Explanation blocks, neutral containers |
| `CppThemeEditorDark` | `#0F172A` | Code blocks and editor (slate-900) |
| `CppThemePrimary` | `#2563EB` | Brand blue, primary buttons, links |
| `CppThemePrimaryHover` | `#1D4ED8` | Pressed/secondary blue |
| `CppThemePrimarySubtle` | `#EFF6FF` | Blue tint backgrounds |
| `CppThemeSecondary` | `#64748B` | Gradient partner, secondary text |
| `CppThemeDivider` | `#E2E8F0` | Borders and separators |
| `CppThemeTextPrimary` | `#0F172A` | Headings/body |
| `CppThemeTextSecondary` | `#475569` | Subtitles |
| `CppThemeTextTertiary` | `#94A3B8` | Hints/disabled |
| `CppThemeSuccess` | `#059669` | Verified/saved |
| `CppThemeSuccessSubtle` | `#ECFDF5` | Success badges |
| `CppThemeError` | `#DC2626` | Errors |
| `CppThemeErrorSubtle` | `#FEF2F2` | Error containers |
| `CppThemeWarning` | `#D97706` | Unsaved/review |
| `CppThemeWarningSubtle` | `#FFFBEB` | Warning badges |

The palette is essentially **Tailwind’s slate + blue/emerald/amber/red**, which is why the UI feels like a modern developer tool (Linear/VS Code family).

**Accessibility note:** `CppThemeTextTertiary` on white is around a 2.5:1 contrast ratio, below WCAG AA (4.5:1) for body text. It is used for placeholders/hints, which is borderline; avoid it for important information.

---

## 2. The Material theme

**File:** `ui/theme/Theme.kt`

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

private val DarkColorScheme = LightColorScheme   // ← dark mode is not implemented
```

`CodeReviewerTheme`:

```kotlin
@Composable
fun CodeReviewerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> LightColorScheme
    }
    ...
    SideEffect {
        window.statusBarColor = colorScheme.background.toArgb()
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = true
    }
}
```

Important facts:

- **Dark mode is a no-op.** `isSystemInDarkTheme()` is accepted but `DarkColorScheme` is literally the light scheme.
- **Dynamic colour is off by default** (the parameter exists but the app never passes it).
- The status bar is painted with the background colour and forced to **dark icons** (`isAppearanceLightStatusBars = true`) regardless of theme. If dark mode is ever added, this must change.
- Screens often bypass `MaterialTheme.colorScheme` and use `CppTheme*` constants directly (especially Editor, History, Documentation). That is why the palette feels consistent even when Material defaults differ.

### Platform theme

`res/values/themes.xml` uses `android:Theme.Material.Light.NoActionBar` — just a shell so the window exists before Compose draws. No colours are defined there.

---

## 3. Typography

**File:** `ui/theme/Type.kt`

Only these styles are overridden:

| Style | Size / line height | Weight |
|---|---|---|
| `headlineLarge` | 32 / 40 sp | Bold |
| `headlineMedium` | 28 / 36 sp | Bold |
| `titleLarge` | 22 / 28 sp | Bold |
| `titleMedium` | 16 / 24 sp | SemiBold |
| `bodyLarge` | 16 / 24 sp | Normal |
| `bodyMedium` | 14 / 20 sp | Normal |
| `labelSmall` | 11 / 16 sp | Medium |

Everything else (`titleSmall`, `bodySmall`, `labelLarge`, `labelMedium`, …) falls back to the Material 3 defaults because `Typography(...)` only replaces the named parameters.

All fonts use `FontFamily.Default` (Roboto on Android). Code blocks explicitly request `FontFamily.Monospace`.

---

## 4. Reusable components

**File:** `ui/components/SharedComponents.kt` unless noted.

| Component | Signature (simplified) | Purpose |
|---|---|---|
| `SectionTitle` | `(title: String)` | Bold section header with vertical padding |
| `StatCard` | `(title, value, icon, modifier)` | Metric card, 110dp tall |
| `ActionCard` | `(title, icon, onClick, modifier, gradientColors)` | Big gradient action tile, 150dp |
| `FeatureBadge` | `(icon, label)` | Small pill used on Welcome |
| `UploadCard` | `(onBrowse)` | File picker card on Code Input |
| `DashboardLinkCard` | `(title, subtitle, icon, iconTint, iconBackground, onClick)` | Dashboard Library row |
| `AnalysisHistoryItem` | `(name, date, status, statusColor, onClick, onShare = null)` | History row |
| `WelcomeCard` | `()` | Gradient greeting card on Dashboard |
| `RecentActivityCard` | `(onClick)` | “Recent Session” card; opens the Editor |
| `AppBottomNavigation` | `(currentScreen, onScreenChange)` | Bottom bar (own file) |

Private helpers that are worth copying rather than duplicating:

| Helper | File | Purpose |
|---|---|---|
| `LabeledTopBarAction` | `EditorScreen.kt` | Icon + 10sp caption, 48dp touch target |
| `SyntaxValidationBar` | `EditorScreen.kt` | Animated validation strip |
| `ResultsInspectionSheet` | `EditorScreen.kt` | Tabbed results sheet |
| `ModernCopyButton` | `EditorScreen.kt` | Outlined copy button + toast |
| `HistoryCopyPill` | `HistoryScreen.kt` | Same idea, smaller |
| `DocCopyButton` | `documentation/DocumentationCommon.kt` | Same idea |
| `PolicySection` | `PrivacyPolicyScreen.kt` | Title + body block |
| `SettingsSection` / `SettingsItem` / `SettingsToggleItem` | `SettingsScreen.kt` | Grouped settings rows |
| `MetricColumn` (private) | `SharedComponents.kt` | Small label/value column |

**Observation:** copy-to-clipboard is implemented **four times** with slight variations. A single `CopyButton(text, label)` component would remove duplication.

---

## 5. Layout patterns you will see everywhere

### `Scaffold`

Every screen has one, for the top bar / bottom bar and insets. `CodeReviewerApp` also has one for the bottom navigation, so scaffolds nest ([chapter 04 §6](04-startup-and-navigation.md#6-scaffolding-and-insets)).

### Scroll + spacing

```kotlin
Column(
    modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
)
```

The app uses `spacedBy` instead of manual `Spacer`s in most lists. Typical padding is 20–24dp; typical gap is 12–16dp.

### Rows with weights

```kotlin
Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    OutlinedButton(modifier = Modifier.weight(1f)) { ... }
    Button(modifier = Modifier.weight(1.5f)) { ... }
}
```

`weight` distributes available width. The Editor’s action bar uses equal weights and `contentPadding = 12.dp` to stop labels wrapping on narrow phones (a documented fix).

### Cards

Rounded corners range from **8dp** (small chips/buttons) to **28dp** (big dashboard cards). Borders use `CppThemeDivider` or `outline` at partial alpha; elevation is usually 0–2dp. The style is flat/bordered rather than shadow-heavy.

### Tabs

`TabRow` + `Tab` with `TabRowDefaults.SecondaryIndicator(...tabIndicatorOffset(...))` and a custom 2.5dp indicator. Used in Documentation, History sheet, Editor sheet.

### Bottom sheet

`ModalBottomSheet` with `skipPartiallyExpanded = false` and a custom drag handle colour. Only the Editor defines one, and it is currently unreachable ([chapter 06 §9](06-the-editor.md#9-results-sheet-vs-documentation)).

### Dark code blocks

```kotlin
Surface(color = CppThemeEditorDark, shape = RoundedCornerShape(12.dp)) {
    Text(
        text = code,
        color = Color(0xFFE2E8F0),
        fontFamily = FontFamily.Monospace,
        fontSize = 12.5.sp,
        lineHeight = 20.sp,
        modifier = Modifier.padding(18.dp).horizontalScroll(rememberScrollState())
    )
}
```

This is the visual signature of the app: a light UI with dark, monospaced code panels.

---

## 6. Accessibility status

**What is done well:**

- Most `IconButton`s have `contentDescription`.
- `LabeledTopBarAction` has a 48dp minimum touch target and a visible label.
- Status is never conveyed by colour alone in the validation bar (icon + text).
- Buttons use real `Button`/`OutlinedButton` semantics rather than clickable `Box`es.

**What could improve:**

- Decorative icons use `contentDescription = null` (correct), but some meaningful ones (bottom nav) rely on the label only — acceptable.
- `CppThemeTextTertiary` contrast is low.
- Text sizes as small as 10–11sp in top-bar captions and badges may be hard to read; they do not scale with user font preferences beyond `sp` scaling (they do scale, but start small).
- No landscape-specific layouts; wide screens get very wide text lines.
- No `@Preview` composables anywhere, so UI cannot be inspected in Android Studio without running the app.

---

## 7. How to change the brand

1. Edit the values in `ui/theme/Color.kt`.
2. Check the `LightColorScheme` mapping in `Theme.kt` — some screens use `MaterialTheme.colorScheme.primary`, others use `CppThemePrimary` directly. Changing `Color.kt` updates both.
3. If you add dark mode, create a real `darkColorScheme(...)` and pass it in `CodeReviewerTheme`.
4. Update the launcher icon background in `res/drawable/ic_launcher_background.xml` to match.
5. The editor colours come from `assets/textmate/themes/light-default.json`, **not** from `Color.kt`. Changing the app palette will not restyle code tokens.

---

## 8. Consistency rules to follow when adding UI

- Prefer existing components over new ones; if you need a variant, add a parameter.
- Use `CppTheme*` tokens, not raw hex values (raw hex appears only for code-text colour).
- Spacing: multiples of 4dp; common values 8/12/16/20/24.
- Corner radius: 8dp small controls, 10–12dp medium cards, 16–28dp hero cards.
- Every screen: `Scaffold` + background colour + consistent top bar colours.
- Every icon-only action: `contentDescription`.
- Every list: stable `key`.
- Long text: `maxLines` + `TextOverflow.Ellipsis`, and test on a 360dp-wide device.

---

[← Previous: State, coroutines & performance](10-state-and-concurrency.md) · [Index](../README.md) · [Next: Build, run & debug →](12-run-and-debug.md)
