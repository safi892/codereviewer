# 12 — Build, run & debug

[← Previous: Theme & UI components](11-theme-and-components.md) · [Index](../README.md) · [Next: End-to-end walkthroughs →](13-end-to-end-walkthroughs.md)

Everything needed to go from a fresh clone to a running app, plus the failures you are most likely to hit.

---

## 1. Prerequisites

| Requirement | Notes |
|---|---|
| **Android Studio** | Latest stable (Ladybug or newer recommended for SDK 36) |
| **JDK 17** | `compileOptions`/`kotlinOptions` target Java 17 |
| **Android SDK 36** | `compileSdk = 36`, `targetSdk = 36` |
| **An emulator or device** | API 24+ |
| **The Python backend** | Running and reachable; see [../SETUP.md](../SETUP.md) |
| **Same network** | For a physical device, phone and laptop must be on the same Wi-Fi |

The Gradle wrapper pins **Gradle 8.14.5**; you do not need to install Gradle yourself.

---

## 2. First-run checklist

### Step 1 — Fix the pinned JDK path (non-original machines)

`gradle.properties` contains:

```properties
org.gradle.java.home=/Users/macbookpro/.sdkman/candidates/java/17.0.8-tem
```

On any other machine, **delete that line** (Android Studio will use its bundled JDK 17) or point it at your own JDK 17. Otherwise every Gradle command fails immediately.

### Step 2 — Check `local.properties`

This file is machine-specific and git-ignored. It must contain:

```properties
sdk.dir=/Users/<you>/Library/Android/sdk
api.base.url=http://<backend-host>:8000/
```

| Situation | `api.base.url` |
|---|---|
| Emulator, backend on the same Mac/PC | `http://10.0.2.2:8000/` |
| Physical device, backend on the same Wi-Fi | `http://<laptop-LAN-IP>:8000/` (e.g. `http://192.168.1.20:8000/`) |
| `adb reverse` tunnel | `http://127.0.0.1:8000/` |

Rules:

- **Trailing slash is required** for Retrofit.
- No spaces around `=`.
- Rebuild after changing it (it is injected into `BuildConfig` at compile time, not read at runtime).

If `api.base.url` is missing, the build falls back to `http://10.0.2.2:8000/`.

### Step 3 — Start the backend

From the backend project (not this repo), follow [../SETUP.md](../SETUP.md). On macOS/Linux, start the model server and then the API:

```bash
./run_model_server.sh --bg
./runserver.sh start
```

Verify:

```bash
curl http://localhost:8000/health
# {"status":"ok"}
```

If that fails, fix the backend before touching the app.

### Step 4 — Open and sync

1. Android Studio → **Open** → select the repository root (the folder containing `settings.gradle.kts`).
2. Wait for **Gradle sync**. The first sync downloads Gradle and all dependencies.
3. If prompted to install SDK 36 / build tools, accept.

### Step 5 — Run

- Select the `app` run configuration.
- Pick an emulator or connected device.
- Press **Run ▶**.

Or from a terminal:

```bash
./gradlew :app:assembleDebug
./gradlew :app:installDebug
adb shell am start -n com.secure.codereviewer/.MainActivity
```

---

## 3. Useful Gradle commands

| Command | Result |
|---|---|
| `./gradlew :app:assembleDebug` | Debug APK in `app/build/outputs/apk/debug/` |
| `./gradlew :app:installDebug` | Build + install on the connected device |
| `./gradlew :app:assembleRelease` | Unsigned release APK (minify is off) |
| `./gradlew :app:testDebugUnitTest` | JVM tests (5 files, 27 tests) |
| `./gradlew :app:connectedDebugAndroidTest` | Instrumented tests on a device |
| `./gradlew :app:lint` | Android Lint report |
| `./gradlew :app:clean` | Delete build outputs |

---

## 4. Emulator vs physical device networking

```mermaid
flowchart LR
    subgraph Emulator
        A[App] -->|"http://10.0.2.2:8000"| B[Host loopback]
    end
    subgraph Physical device
        C[App] -->|"http://192.168.1.x:8000"| D[Laptop LAN IP]
    end
    B --> E[Python backend :8000]
    D --> E
```

**Why `10.0.2.2`?** Inside the Android emulator, `127.0.0.1` is the emulator itself. `10.0.2.2` is a special alias for the host machine’s loopback.

**Physical device alternatives:**

1. Find the laptop IP: `ipconfig getifaddr en0` (macOS Wi-Fi) or `hostname -I` (Linux).
2. Ensure the backend listens on `0.0.0.0`, not only `127.0.0.1`.
3. Allow port 8000 through the firewall.
4. Or use a USB tunnel:

   ```bash
   adb reverse tcp:8000 tcp:8000
   ```

   and set `api.base.url=http://127.0.0.1:8000/`.

`usesCleartextTraffic="true"` is already set, so plain HTTP works. If you switch to HTTPS with a self-signed certificate, you will need a network security config to trust it.

---

## 5. Troubleshooting table

| Symptom | Cause | Fix |
|---|---|---|
| Gradle fails instantly with “Java home … does not exist” | Hard-coded JDK path in `gradle.properties` | Remove the line or set your own path |
| `SDK location not found` | Missing/invalid `sdk.dir` | Add it to `local.properties`, or set `ANDROID_HOME` |
| “compileSdk 36 not installed” | SDK platform missing | SDK Manager → install Android 16 (API 36) |
| App builds but every request fails | Wrong `api.base.url`, backend down, firewall | `curl` the health endpoint from the same network |
| `CLEARTEXT communication not permitted` | Cleartext disabled (e.g. after editing the manifest) | Keep `usesCleartextTraffic="true"` for dev, or use HTTPS |
| Login returns “Request failed. Please try again.” | Server unreachable or returned no usable message | Check backend logs and logcat |
| Login returns a server validation error | Password/email rules | The message from the server is shown in the red box |
| History says “Session expired” | 401 | Log out and log in again |
| Analyze spins for 5 minutes then times out | Model slow/unavailable | Check backend; `callTimeout` is 300 s |
| Syntax bar never appears | Backend `/validate-code` unreachable | It fails silently; check logcat/curl |
| Editor opens with a long freeze | Grammar preload not finished and device slow | Expected only on first open; preload runs at startup |
| App restarts at splash after rotating | `remember` navigation + splash delay | Known issue ([chapter 14](14-known-issues-and-roadmap.md)) |
| “Open in Editor” opens with old code | Debounce/pending key interaction | Press Analyze/Save first; see [chapter 06 §5](06-the-editor.md#5-text-synchronisation) |
| `adb: no devices` | Emulator not started / USB debugging off | Start emulator or enable developer options |

---

## 6. Debugging tools

### Logcat

```bash
adb logcat | grep -iE "okhttp|retrofit|codereviewer|EditorViewModel|EditorSetup"
```

- Debug builds print full HTTP bodies (minus the `Authorization` header).
- `EditorSetup` logs grammar/theme failures under the tag `EditorSetup`.
- `EditorViewModel` logs file I/O failures under `EditorViewModel`.

### Check what the app actually sends

Since logging is `BODY` in debug, look for lines beginning with `--> POST` and `<-- 200` in logcat.

### Verify the backend independently

```bash
curl -X POST http://localhost:8000/analyze \
  -H "Content-Type: application/json" \
  -d '{"code":"int main(){return 0;}"}'
```

If curl works but the app fails, the problem is the URL/permissions, not the server.

### Inspect local state

- Preferences: `adb shell run-as com.secure.codereviewer cat shared_prefs/auth_prefs.xml`
- History cache: `adb shell run-as com.secure.codereviewer ls cache/`
- Database is server-side only.

### Layout debugging

Enable **Layout Inspector** in Android Studio while the app runs. There are no `@Preview` functions, so this is the main visual tool.

---

## 7. Release builds

```bash
./gradlew :app:assembleRelease
```

Current release configuration:

- `isMinifyEnabled = false` → larger APK, readable stack traces.
- No signing config in `build.gradle.kts` → the APK is unsigned (Android Studio may generate a debug-signed variant for local testing).
- Cleartext HTTP remains enabled.
- Version code/name: `1` / `1.0`.

Before distributing:

1. Add a `signingConfigs` block + keystore (never commit it).
2. Enable minification and add keep rules for Retrofit/Gson models.
3. Switch to HTTPS and set `usesCleartextTraffic` to `false` (or use a debug-only network security config).
4. Move the token to encrypted storage.
5. Align the displayed version with `versionName`.
6. Remove the unused storage permissions.
7. Test on a release build — Compose debug performance is not representative.

---

## 8. Tests

The project has **5 JVM test files (27 tests)** plus one instrumented template:

| Test file | `@Test` count | Covers |
|---|---:|---|
| `ExampleUnitTest.kt` | 1 | template `2 + 2 == 4` |
| `data/api/FunctionModelsTest.kt` | 3 | function/model helpers |
| `data/api/FunctionFallbackTest.kt` | 8 | rebuilding functions from commented code |
| `data/api/OptimizeModelsTest.kt` | 2 | optimization model helpers |
| `ui/screens/documentation/CallableCodeTest.kt` | 13 | callable function-name detection |
| `androidTest/.../ExampleInstrumentedTest.kt` | — | template package-name check |

Still untested: ViewModels, repositories and most screens. Good next targets:

| Target | Why | How |
|---|---|---|
| `HistoryViewModel` | Pure pagination/merge logic | Inject a fake repository (needs constructor injection) |
| `AuthRepository.errorMessage` | Message precedence | Extract or test via mocked `Response` |
| `validateSignup` | Pure function | Make it `internal` and unit test |
| `EditorViewModel` validation pipeline | Debounce/cancel behaviour | `kotlinx-coroutines-test` + `StandardTestDispatcher` |

To make ViewModels testable, replace `private val repository = CodeRepository()` with constructor injection:

```kotlin
class EditorViewModel(
    private val repository: CodeRepository = CodeRepository()
) : ViewModel()
```

---

[← Previous: Theme & UI components](11-theme-and-components.md) · [Index](../README.md) · [Next: End-to-end walkthroughs →](13-end-to-end-walkthroughs.md)
