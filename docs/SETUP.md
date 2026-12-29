# Setup

This repository contains only the Android app. The Python backend is a separate project and must be running before the app can analyze code.

## Android app

### Prerequisites

- Android Studio (latest stable recommended for SDK 36)
- JDK 17 (the module targets Java 17)
- Android SDK 36 (`compileSdk = 36`, `targetSdk = 36`; `minSdk = 24`)
- An emulator or device running API 24+

The Gradle wrapper pins Gradle 8.14.5; you do not need to install Gradle separately.

### Configure `local.properties`

Create or edit `local.properties` in the repository root:

```properties
sdk.dir=/path/to/Android/sdk
api.base.url=http://10.0.2.2:8000/
```

Notes:

- The trailing slash in `api.base.url` is required.
- If `api.base.url` is missing, the build uses `http://10.0.2.2:8000/`.
- The value is injected into `BuildConfig.API_BASE_URL` at build time, so rebuild after changing it.
- For a physical device, use the computer's LAN address, for example `http://192.168.1.20:8000/`.

### Build and run

```bash
./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

Or open the repository in Android Studio, select the `app` configuration, and press **Run**.

If `gradle.properties` pins `org.gradle.java.home` to a path that does not exist on your machine, remove that line or point it at your own JDK 17.

## Backend (separate repository)

The backend is not in this repository. From the backend project folder:

- macOS/Linux: start the model server, then the API:
  ```bash
  ./run_model_server.sh --bg
  ./runserver.sh start
  ```
- Windows: run `setup.bat`.
- Check that it is alive:
  ```bash
  curl http://localhost:8000/health
  ```

See the backend README for model paths, environment variables, and the current list of endpoints. The app reads its base URL from `api.base.url`, not from a hard-coded host.
