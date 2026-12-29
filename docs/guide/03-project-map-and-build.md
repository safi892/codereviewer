# 03 — Project map & build system

[← Previous: Android & Compose crash course](02-android-compose-primer.md) · [Index](../README.md) · [Next: Startup & navigation →](04-startup-and-navigation.md)

This chapter answers: *what is every file and folder, and where does the build get its configuration from?*

---

## 1. Repository tree

```
codeReviewer/
├── app/                            ← the Android application module
│   ├── build.gradle.kts            ← module build config (SDK levels, dependencies)
│   ├── proguard-rules.pro          ← rules for release shrinking (currently unused)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml ← declares the Activity, permissions, app theme
│       │   ├── assets/
│       │   │   └── textmate/       ← C++ grammar + theme JSON for the editor
│       │   │       ├── languages.json
│       │   │       ├── cpp/cpp.tmLanguage.json
│       │   │       └── themes/light-default.json
│       │   ├── java/com/secure/codereviewer/
│       │   │   ├── MainActivity.kt
│       │   │   ├── data/           ← networking + storage (non-UI code)
│       │   │   ├── ui/             ← Compose screens, components, theme
│       │   │   └── util/           ← editor setup helpers
│       │   └── res/                ← icons, strings, XML themes, backup rules
│       ├── test/                   ← JVM unit tests (5 files, 27 tests)
│       └── androidTest/            ← on-device instrumented test (template only)
├── docs/                           ← documentation (this guide lives in docs/guide)
├── gradle/
│   ├── libs.versions.toml          ← version catalog: dependency versions in one place
│   └── wrapper/                    ← pinned Gradle version (8.14.5)
├── build.gradle.kts                ← root build file (plugins declared, nothing else)
├── settings.gradle.kts             ← module list + repositories
├── gradle.properties               ← JVM args, AndroidX flags, **hard-coded JDK path**
├── local.properties                ← SDK path + backend URL (machine-specific, not committed)
├── gradlew / gradlew.bat           ← Gradle wrapper scripts
└── .gitignore
```

### Package layout inside `com.secure.codereviewer`

| Package | Responsibility | Key files |
|---|---|---|
| *(root)* | App entry point, build flags | `MainActivity.kt`, `AppConfig.kt` |
| `data` | Shared history events | `HistoryEvents.kt` |
| `data/api` | HTTP interface, request/response models, client setup | `CodeApiService.kt`, `RetrofitClient.kt`, `AnalyzeModels.kt`, `AuthModels.kt`, `ShareModels.kt`, `QuizModels.kt`, `FunctionFallback.kt` |
| `data/repository` | Business-level API wrappers, error handling, caching | `AuthRepository.kt`, `CodeRepository.kt`, `ShareRepository.kt`, `QuizRepository.kt` |
| `data/local` | Device storage | `AuthStorage.kt`, `HistoryStorage.kt`, `FavoritesDbHelper.kt` |
| `ui/screens` | One package per screen; screen-level ViewModels | `MainApp.kt`, `dashboard/`, `history/`, `editor/`, `documentation/`, `codeinput/`, `favorites/`, `share/`, `multifile/`, `topusers/`, `quiz/`, `settings/`, `privacy/`, `welcome/` |
| `ui/components` | Reusable UI pieces | `SharedComponents.kt`, `AppBottomNavigation.kt` |
| `ui/theme` | Design tokens | `Color.kt`, `Type.kt`, `Theme.kt` |
| `util` | Non-UI helpers | `EditorSetup.kt` |

**Why this matters:** the folder structure mirrors the architecture. If a change is about “how the UI looks”, it probably belongs in `ui/`. If it is about “where data comes from”, it belongs in `data/`.

---

## 2. Gradle in 90 seconds

Gradle is the build tool. It reads Kotlin build scripts (`.gradle.kts`), downloads dependencies, compiles Kotlin, packages resources, and produces an APK.

There are three levels:

1. **`settings.gradle.kts`** — which modules exist and which repositories to download from.
2. **Root `build.gradle.kts`** — plugin versions shared by all modules.
3. **`app/build.gradle.kts`** — the actual Android configuration.

### `settings.gradle.kts`

```kotlin
rootProject.name = "codeReviewer"
include(":app")
```

Also limits which groups come from Google’s Maven repository and sets `FAIL_ON_PROJECT_REPOS` (modules cannot add their own repositories). This speeds builds and centralises dependency sources.

### Root `build.gradle.kts`

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android)      apply false
    alias(libs.plugins.kotlin.compose)      apply false
}
```

`apply false` means “make this plugin available, but don’t apply it to the root project”. The app module applies them for real.

### `app/build.gradle.kts` — the important parts

```kotlin
android {
    namespace = "com.secure.codereviewer"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.secure.codereviewer"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    }
    ...
    buildFeatures {
        compose = true
        buildConfig = true
    }
}
```

| Setting | Meaning |
|---|---|
| `namespace` | Kotlin/Java package for generated `R` and `BuildConfig` classes |
| `applicationId` | The unique ID on the device; can differ from namespace |
| `compileSdk` | Which Android SDK the code is compiled against |
| `minSdk = 24` | Oldest device supported (Android 7.0) |
| `targetSdk = 36` | Behaviour contract for newer Android versions |
| `versionCode` | Integer used by stores to order versions |
| `versionName` | Human-readable version (the UI hard-codes “2.4.0” instead — see chapter 14) |
| `buildFeatures.compose` | Enables the Compose compiler plugin |
| `buildFeatures.buildConfig` | Generates `BuildConfig.java` so `BuildConfig.API_BASE_URL` exists |

### The backend URL is injected at build time

At the top of `app/build.gradle.kts`:

```kotlin
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}
val apiBaseUrl = localProperties.getProperty("api.base.url", "http://10.0.2.2:8000/")
```

Then:

```kotlin
buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
```

So:

- Put `api.base.url=http://<host>:8000/` in `local.properties`.
- If missing, it falls back to `http://10.0.2.2:8000/` (the emulator’s alias for your computer’s `localhost`).
- The value ends up in `BuildConfig.API_BASE_URL`, read by `RetrofitClient`.
- **Trailing slash matters** for Retrofit base URLs.

`local.properties` is machine-specific and must not be committed. The current file also contains `sdk.dir`.

### Java 17 is pinned to one machine

`gradle.properties` contains:

```properties
org.gradle.java.home=/Users/macbookpro/.sdkman/candidates/java/17.0.8-tem
```

**Gotcha:** on any other computer this path does not exist and Gradle will fail before doing anything. Delete that line (or point it at your own JDK 17) when copying the project. See [chapter 12](12-run-and-debug.md).

---

## 3. Dependencies — what each one is for

Versions live in `gradle/libs.versions.toml` (the “version catalog”). `app/build.gradle.kts` refers to them as `libs.*`.

| Dependency | Why it is here |
|---|---|
| `androidx.core:core-ktx` | Kotlin extensions over Android framework classes |
| `androidx.lifecycle:lifecycle-runtime-ktx` | `lifecycleScope`, lifecycle-aware coroutines |
| `androidx.lifecycle:lifecycle-viewmodel-compose` | `viewModel()` inside Composables |
| `androidx.activity:activity-compose` | `setContent`, `rememberLauncherForActivityResult` |
| Compose BOM + `ui`, `ui-graphics`, `material3` | The entire UI toolkit |
| `material-icons-extended` | The large icon set used across screens |
| `desugar_jdk_libs` | Makes `java.time` (e.g. `OffsetDateTime`) work on API 24 |
| `sora-editor:editor` | The code editor View |
| `sora-editor:language-textmate` | TextMate tokenisation/highlighting |
| `kotlinx-coroutines-android` | Coroutines on Android (`Dispatchers.Main`) |
| `retrofit2:retrofit` + `converter-gson` | HTTP client + JSON conversion |
| `okhttp3:logging-interceptor` | Pretty network logs in debug builds |
| `junit`, espresso, compose-ui-test | Test scaffolding (JVM unit tests use `junit`; the instrumented test is a template) |

**Beginner note:** `implementation` dependencies are compiled into the app. `testImplementation` and `androidTestImplementation` are only available to tests. `debugImplementation` only in debug builds (e.g. Compose tooling).

### Release build

```kotlin
buildTypes {
    release {
        isMinifyEnabled = false
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
}
```

- `isMinifyEnabled = false` → **no code shrinking/obfuscation**.
- `proguard-rules.pro` is the untouched template.
- If you turn shrinking on, you must keep Retrofit/Gson model classes, or JSON parsing will break at runtime.

---

## 4. The manifest

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />
<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE"
    android:maxSdkVersion="28" />

<application
    android:allowBackup="true"
    android:usesCleartextTraffic="true"
    android:theme="@style/Theme.CodeReviewer">
    <activity android:name=".MainActivity" android:exported="true">
        <intent-filter>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LAUNCHER" />
        </intent-filter>
    </activity>
</application>
```

| Item | Explanation |
|---|---|
| `INTERNET` | Required for every network call |
| `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` | **Not actually needed** — files are opened with SAF. Leftovers from an earlier approach. |
| `android:exported="true"` | Required for the launcher Activity on Android 12+ |
| `usesCleartextTraffic="true"` | Allows plain `http://` (needed for a LAN dev server) |
| `allowBackup="true"` | Android may back up app data, including the auth preferences |
| `Theme.CodeReviewer` | A plain platform theme (`android:Theme.Material.Light.NoActionBar`); actual colours come from Compose |

### Backup rules

`res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml` are the untouched Android Studio templates (everything commented out). With `allowBackup=true`, the login token can therefore be included in cloud backup. Worth tightening for a production build.

---

## 5. Assets: the C++ grammar

`app/src/main/assets/textmate/` holds:

- `languages.json` — registry entry telling Sora where the C++ grammar is.
- `cpp/cpp.tmLanguage.json` — a ~550 KB TextMate grammar, the source of syntax highlighting.
- `themes/light-default.json` — the editor colour theme.

These are read at runtime by `EditorSetup.preload()` on a background thread. They are **not** compiled into Kotlin; they are packaged as-is.

---

## 6. Resources

| File | Purpose |
|---|---|
| `res/values/strings.xml` | Only `app_name` — the UI text is hard-coded in Kotlin |
| `res/values/colors.xml` | Legacy colour resource (Compose uses `Color.kt` instead) |
| `res/values/themes.xml` | The one platform theme |
| `res/drawable/ic_launcher_*` | Adaptive launcher icon layers |
| `res/mipmap-anydpi-v26/` | Adaptive icon definitions |
| `res/xml/*` | Backup/extraction rules |

**Beginner note:** because UI strings are literals in Kotlin, the app cannot be translated without code changes. Moving them to `strings.xml` is a good first refactor.

---

## 7. “I want to change X” quick table

| Goal | File(s) to edit |
|---|---|
| Point the app at a different backend | `local.properties` → `api.base.url`, then rebuild |
| Change the app name shown by Android | `res/values/strings.xml` → `app_name` |
| Change brand colours | `ui/theme/Color.kt` |
| Change fonts/sizes | `ui/theme/Type.kt` |
| Add a screen | `ui/screens/MainApp.kt` (`Screen` enum + `when`) and a new package |
| Add an API call | `data/api/CodeApiService.kt` + models + `CodeRepository` |
| Change the editor theme | `assets/textmate/themes/light-default.json` and/or `EditorSetup` |
| Change min Android version | `app/build.gradle.kts` → `minSdk` |
| Bump the app version | `app/build.gradle.kts` → `versionCode`/`versionName` **and** the hard-coded “2.4.0” strings in Welcome/Settings |

The full per-file map is in [chapter 16](16-code-map.md).

---

[← Previous: Android & Compose crash course](02-android-compose-primer.md) · [Index](../README.md) · [Next: Startup & navigation →](04-startup-and-navigation.md)
