# Agent / contributor notes

Everything needed to build, test and publish this repository. User-facing
documentation lives in `README.md`.

## Working rules

- **Do not run test or publish operations unless explicitly asked to.**
  That includes local `gradlew ... test` / `publish*` tasks, triggering the
  `test` or `publish` GitHub Actions workflows, and anything else that
  performs a test run or a publication (pushing to `main` triggers the
  `test` workflow — only push when a test run is wanted).

## Layout

- `gradle/libs.versions.toml` — version catalog (Kotlin 2.4.21, AGP 9.5.3, KTreeSitter; build-logic dependencies are declared here too)
- `build-logic/` — in-house `tree-sitter-grammar` plugin (grammar file generation, JNI/CMake scaffolding, cinterop
  wiring) plus the `tree-sitter-language` convention plugin driving every `languages/*` module, and the
  `jni-language` convention plugin for the per-language per-platform JNI modules
- `languages/<name>/` — one KMP module per grammar; its grammar repository is pinned as a **git submodule**
  (SSH URL) under `languages/<name>/tree-sitter-<name>` by its release tag
- `jni/<lang>-<platform>/` — JNI modules are generated at configuration time by `settings.gradle.kts` under
  `build/jni-modules/` (gitignored); each packages the native library that `:languages:<lang>:buildJni` built for
  its platform at `lib/<os>/<arch>/libktreesitter-<lang>.<ext>`
- `example/` — Compose Multiplatform playground (desktop JVM, Android, iOS, macOS)

Grammar quirks: `tsx` and `typescript` share the tree-sitter-typescript repository; `csv`, `psv` and `tsv` share
the tree-sitter-csv repository (`csv/src`, `psv/src`, `tsv/src`); `ocaml` builds the `grammars/ocaml` grammar;
`php` builds `php/src`; `xml` builds `xml/src`. `go-sum` (`tree_sitter_gosum`) and `gpg-config`
(`tree_sitter_gpg`) have C entry points that do not follow `tree_sitter_<name>`, so their symbols are overridden
in `tree-sitter-language.gradle.kts`. Several tree-sitter-grammars repositories keep headers under
`bindings/c/tree_sitter/` (listed in `subdirHeaderGrammars`) instead of `bindings/c/`.

## Building

```bash
./gradlew :languages:java:jvmTest             # JVM (builds JNI lib via CMake)
./gradlew :languages:java:macosArm64Test      # Kotlin/Native (cinterop)
./gradlew :languages:java:compileAndroidMain  # Android
./gradlew :example:run                        # Compose desktop playground
```

Requires JDK 17+ (JDK 21 recommended), the Android SDK with NDK (see `gradle.properties`), and CMake for JNI builds.
Gradle 9.9.4 / AGP 9.5.3 / Kotlin 2.4.21.

Submodules are pinned with SSH URLs. In CI (and anywhere SSH is unavailable) rewrite them before checkout:

```bash
git config --global url."https://github.com/".insteadOf "git@github.com:"
```

## Versioning

Each language module publishes as `<kmp-version>-fixed.<grammar-version>` (semver: the KMP library version with
the grammar version as the prerelease part), e.g. tree-sitter-java v0.23.5 -> `1.0.3-fixed.0.23.5`,
tree-sitter-xml v0.7.0 -> `1.0.3-fixed.0.7.0`.

- The KMP version is independent per language via the `kmp.version.<lang>` property in `gradle.properties`
  (the 34 original languages are pinned at `1.0.3`; languages without an entry default to `1.0.0`).
- The grammar version is resolved from the pinned submodule at build time by the shared
  `resolveGrammarVersion()` in `build-logic/src/main/kotlin/cn/enaium/treesitter/languages/plugin/GrammarVersion.kt`:
  the nearest version-like tag reachable from HEAD (`v1.2.3` or `1.2.3`; non-version tags such as `stable` and
  prereleases are excluded), falling back to `package.json` `version` for grammars without version tags
  (`cyberchef`, `firrtl`, `move`, `po`, `re2c`, `tcl`, `ungrammar`, `vue`, `zsh`). Shallow CI checkouts are
  unshallowed and tags fetched before retrying.

No root-level `project.version` is used.

## Publishing

Published to Maven Central with [com.vanniktech.maven.publish](https://github.com/vanniktech/gradle-maven-publish-plugin) 0.37.0.

Coordinates:

- `cn.enaium.treesitter:treesitter-languages-<lang>-kmp` (KMP metadata) and its targets: `-kmp-jvm` (pure-Java JVM
  jar), `-kmp-android` (AAR), `-kmp-linuxx64`, `-kmp-linuxarm64`, `-kmp-mingwx64`, `-kmp-macosarm64`,
  `-kmp-iosarm64`, `-kmp-iossimulatorarm64` (klibs with the embedded `libtree-sitter-<lang>.a` static library)
- `cn.enaium.treesitter:treesitter-languages-<lang>-kmp-jni-<platform>` for the per-platform JNI jars
  (`darwin-aarch64`, `darwin-x86_64`, `linux-x86_64`, `linux-aarch64`, `windows-x86_64`), each embedding the native
  grammar library at `lib/<os>/<arch>/libktreesitter-<lang>.<ext>` (no `lib` prefix on Windows `.dll`)

The JVM publication's POM carries all five JNI artifacts as `runtime` dependencies (injected in
`GenerateMavenPom` because in-build dependencies on the generated JNI projects are project dependencies and are
not rendered into the POM). The generated binding's `libPath()` picks the native library matching the consumer's
OS/arch from whichever JNI jar dependency resolution selected.

Local publishing:

```bash
./gradlew :languages:java:publishToMavenLocal          # java jvm jar + metadata + klibs + android
./gradlew :jni:java-darwin-aarch64:publishToMavenLocal # single platform jni artifact
```

The `jni-language` convention plugin also uses `com.vanniktech.maven.publish` (publication name `maven`, tasks
`publishMavenPublicationToMavenCentralRepository`).

### CI

- `.github/workflows/test.yml` (push/PR, all languages): each runner builds every language's `buildJni` for its
  platform, publishes every language's jvm jar and its platform's JNI jars to Maven Local, and verifies — with a
  Python zipfile check on all five runners — that every JNI jar contains its native library.
  `-Pjni.os` / `-Pjni.arch` override the host platform to cross-compile `linux-aarch64` (gcc-aarch64-linux-gnu)
  and `darwin-x86_64` (CMAKE_OSX_ARCHITECTURES).
- `.github/workflows/publish.yml` (manual `workflow_dispatch` only): one job per platform. `publish-macos`
  publishes jvm jars, KMP metadata and Apple klibs plus darwin-aarch64 JNI; `publish-linux` publishes
  linuxX64/linuxArm64/mingwX64 klibs, the android AAR (NDK installed in the job) and linux-x86_64 JNI;
  `publish-darwin-x64`, `publish-linux-arm64` and `publish-windows` publish the remaining JNI platforms.
  Already-published steps use `continue-on-error` so a re-run of a partially published version still publishes the
  missing artifacts; a failed Gradle build does not trigger the automatic Central release, so each required
  publication runs in its own successful step.
  Required secrets: `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`, `SIGNING_KEY` (base64 `.gpg` key ring),
  `SIGNING_KEY_ID`, `SIGNING_PASSWORD`.

## Build-logic notes

- `cinterop` static-library compilation (`libsDir/<konanTarget>/libtree-sitter-<lang>.a`) happens in the
  `CInteropProcess.doFirst` for every cinterop task (main and test); the Kotlin/Native prebuilt distribution is
  resolved at execution time (it is downloaded during CI builds, so configuration time must not require it).
- `buildJni`'s `jniOs`/`jniArch` are declared as task inputs so a cross build after a native one re-runs instead of
  being skipped as UP-TO-DATE.
- `buildJni` installs `LIBRARY`, `ARCHIVE` and `RUNTIME` targets to `CMAKE_INSTALL_LIBDIR` (Windows `.dll` is a
  RUNTIME artifact; installing only `ARCHIVE` left Windows jars empty).
- `jni-language` fails `processResources` if no native library was packaged, and `buildJni` fails if no native
  library was installed.
- KTreeSitter 0.27.0 no longer publishes a `macosX64` klib, so the language modules expose
  linuxX64/linuxArm64/mingwX64/macosArm64/iosArm64/iosSimulatorArm64 native targets (no `macosX64`); the
  darwin-x86_64 JNI jar still serves JVM consumers on Intel macOS.
- The `tree-sitter-grammar` plugin in `build-logic/` is a port of the upstream
  `io.github.tree-sitter.ktreesitter-plugin`; the published Gradle plugin is not used.
- AGP 9's `com.android.kotlin.multiplatform.library` plugin has no `externalNativeBuild` DSL, so the Android JNI
  library is compiled directly with the NDK toolchain into `src/androidMain/jniLibs` (arm64-v8a, armeabi-v7a,
  x86_64).
- Compose Multiplatform publishes native desktop artifacts only for macosArm64, not linuxX64/mingwX64, so
  the example targets macosArm64/iOS plus Android/JVM.
