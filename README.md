# Gemora Native

An Android app that renders streaming AI model responses as a native Compose UI — no WebView.

Gemora is built for immersive role-play, story continuation, and AI character conversations on
narrow phone screens. Model output arrives as a stream of markup; Gemora parses it incrementally
and turns it into real Compose components, keeping story, dialogue, scene metadata, status panels,
and reasoning state visually distinct while the response is still arriving.

- **Package:** `com.workflowai.gemora.native`
- **Version:** 2.3.10 (versionCode 240)
- **Design docs:** [PRODUCT.md](PRODUCT.md) (purpose, users, principles) · [DESIGN.md](DESIGN.md) (color tokens, components, responsive rules)

## Why it exists

Rendering model output in a WebView is easy but leaks transport markup, exposes private
chain-of-thought, and breaks down on narrow screens. Gemora takes the opposite approach: a
streaming parser converts model markup into a typed `RenderDocument`, and Compose renders that
document natively.

The rules this follows are spelled out in [PRODUCT.md](PRODUCT.md); the load-bearing ones:

- Show safe visible content as soon as its protocol meaning is known.
- Keep fold state and parsing identity stable across streaming, so a panel doesn't jump or
  collapse as more tokens arrive.
- Treat malformed model markup as recoverable input, never as UI code.

## Requirements

| | |
|---|---|
| JDK | 17 |
| Android SDK | compileSdk 36, minSdk 24, targetSdk 36 |
| Gradle | 8.14.3 (via the bundled wrapper) |
| Android Gradle Plugin | 8.13.0 |
| Kotlin | 2.3.21 |

You do not need Gradle installed — use the `gradlew` / `gradlew.bat` wrapper. Point the build at
your SDK with a `local.properties` file at the repo root (git-ignored):

```
sdk.dir=/path/to/Android/sdk
```

## Build and run

Assemble a debug APK:

```bash
./gradlew assembleDebug
```

Install onto a connected device or emulator:

```bash
./gradlew installDebug
```

The debug build uses the `.debug` application ID suffix, so it installs alongside a release build
rather than replacing it.

## Tests

Run the JVM unit tests across all modules:

```bash
./gradlew test
```

The suite is concentrated in `core:parser` — 16 of the 24 unit-test source files cover streaming
parse, visibility filtering, reasoning gating, and protocol compliance, because that is where
malformed model output does the most damage. `core:data` covers persistence and render-document
encoding, and `core:network` covers DeepSeek SSE handling against a `MockWebServer`.

There is also one instrumented Compose UI test, which needs a connected device or emulator:

```bash
./gradlew connectedDebugAndroidTest
```

> **Note for Windows users with non-ASCII paths.** If the repo lives under a path containing CJK
> characters, the forked JUnit worker can misdecode it and fail with `ClassNotFoundException`
> before any test runs. The `app` and `core:network` build scripts work around this by staging an
> ASCII-only copy of the test classpath under the system temp directory. This is why those modules
> have extra `prepareAscii*UnitTestClasspath` tasks.

## Release builds

```bash
./gradlew assembleRelease
```

Release signing is optional and reads from `../.tooling/signing/signing.properties` — deliberately
outside the repository, so no key material is ever committed. When that file is absent the release
build still assembles, just unsigned. Passwords can be supplied by environment variable instead of
the properties file:

| Variable | Purpose |
|---|---|
| `GEMORA_KEYSTORE_PASSWORD` | Keystore password |
| `GEMORA_KEY_ALIAS` | Key alias |
| `GEMORA_KEY_PASSWORD` | Key password |

Minification is intentionally disabled for release. The renderer and Room schema are still
evolving, and keeping the build unminified avoids toolchain metadata rewriting while that
settles.

## Module layout

The project is a multi-module Gradle build (root project `GemoraNative`):

```
app/              Application entry point, ViewModel, navigation, fold/branch state
core/model        Domain models, DeepSeek wire types, RenderDocument / RenderNode
core/parser       Streaming markup parser, visibility filter, reasoning gate, protocol contract
core/data         Room database, DAOs, repository, settings, encrypted API-key storage
core/network      DeepSeek API client with SSE streaming over OkHttp
core/design       Theme and shared Compose components
feature/matrix    Character ("Mora") library and sorting
feature/chat      Conversation surface and rich-content rendering
feature/editor    Character editor and image cropping
feature/settings  App settings and per-conversation model parameters
migration-bridge  Library module (namespace ...gemora.migration), wired up but not yet implemented
```

Dependencies flow one way: `feature/*` and `app` depend on `core/*`, never the reverse.
`migration-bridge` currently has no sources — it declares dependencies on `core:model` and
`core:data` and is not yet consumed by `app`.

### Navigation

Navigation is not route-based. `GemoraViewModel` holds a sealed `AppDestination` hierarchy
(`Matrix`, `Chat`, `Editor`, `Crop`, `Settings`, `ModelParameters`) and `GemoraApp` renders it with
`AnimatedContent`, choosing a transition from the relative depth of the two destinations. Transitions
run in the 150–230ms range and collapse to a short cross-fade when the user has enabled reduced
motion.

## Tech stack

- **UI:** Jetpack Compose (BOM 2026.06.00), Material 3
- **Persistence:** Room 2.8.4 (schema version 6), DataStore Preferences 1.2.0
- **Networking:** OkHttp 4.12.0, Gson 2.11.0, DeepSeek chat completions over SSE
- **Async:** Kotlin Coroutines 1.10.2 with `Flow`

## API keys

The DeepSeek API key is encrypted with `AES/GCM/NoPadding` and stored as ciphertext in
SharedPreferences. The encryption key itself is generated in the `AndroidKeyStore` and is
non-exportable, so the plaintext key is never written to the database or included in exports.

Enter your key in the app's settings screen. Do not commit keys to the repository.

## Accessibility

Application-owned UI targets WCAG AA contrast, and model-authored colors are contrast-checked
before display rather than trusted as-is. The app respects Android system font scaling, soft-wraps
long content instead of truncating it, and provides a reduced-motion path for fold and navigation
transitions. Layouts are validated at 360dp, 412dp, 1080x1920, and at enlarged font scales.
