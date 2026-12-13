# Build instructions

## Requirements

- JDK 21 (the build targets Java 17 bytecode)
- Android SDK with **compileSdk 37**, build-tools 36.x, platform-tools
- Gradle wrapper (included) — no local Gradle install needed
- A Cloudflare Worker deployment for the catalogue (see `backend/`)

## 1. Point the app at your Worker

The Worker URL is **public, not a secret**. It is baked in at build time:

```bash
./gradlew :app:assembleDebug -PFLIXORA_BACKEND_URL=https://flixora-api.<sub>.workers.dev
```

or export `FLIXORA_BACKEND_URL` in the environment. If it is omitted, the app
still installs and offers **Settings → Backend** to enter the URL on device
(it runs a `/health` probe before saving).

No TMDB or Wyzie key ever enters the APK. They live only in Worker secrets:

```bash
cd backend/cloudflare-worker
npx wrangler secret put TMDB_ACCESS_TOKEN
npx wrangler secret put WYZIE_API_KEY
npx wrangler deploy
```

## 2. Build

```bash
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease      # release (currently signed with the debug key)
./gradlew :app:testDebugUnitTest    # 25 unit tests
./gradlew :app:lintDebug            # lint (errors fail the build)
```

## 3. CI builds the deliverable APK

`.github/workflows/android.yml` runs on every push to `main`:
credential-leak gate → compile → unit tests → lint → assembleDebug →
assembleRelease → APK size report → manifest verification → artifact upload.

Set the repository variable once:

```
Settings → Secrets and variables → Actions → Variables
FLIXORA_BACKEND_URL = https://flixora-api.<sub>.workers.dev
```

Download the APK from the run's **Artifacts**, or from the release page.

## 4. Optional: enable streaming providers

By default `/v1/providers` returns an empty list and the app says
"No authorised source is configured". To enable specific providers:

```bash
npx wrangler secret put PROVIDER_ALLOWLIST     # e.g. vidsrc,vidrift,vidnest
```

**Read `docs/PROVIDER_COMPATIBILITY.md` first.** It documents, with evidence,
that six of the ten providers were unreachable or refused automated clients at
test time, and that these hosts redistribute commercial content without a
licence in most jurisdictions — enabling one is an assertion by the operator
that they hold distribution rights.

## 5. Release signing (not yet configured)

Current release builds are signed with the standard debug key. To make a real
release build, generate a keystore and add three Actions secrets:

```bash
keytool -genkey -v -keystore release.jks -keyalg RSA -keysize 4096 \
        -validity 10000 -alias flixora
```

Then add `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`
and wire a `signingConfigs.release` block in `app/build.gradle.kts`.
