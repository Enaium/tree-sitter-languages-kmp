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

The JVM publication (`-kmp-jvm`) carries the five JNI artifacts as `runtime` dependencies, so referencing only
`-kmp-jvm` transitively resolves the native libraries for every platform (`darwin-aarch64`, `darwin-x86_64`,
`linux-x86_64`, `linux-aarch64`, `windows-x86_64`). They are regular Gradle dependencies rendered into the POM
and module metadata; `GenerateMavenPom` injects any missing entries as a safety net. The generated binding's
`libPath()` picks the native library matching the consumer's OS/arch from whichever JNI jar dependency resolution
selected.

Single-language publishing and cross-compilation:

```bash
# Publish one grammar's KMP module (jvm/android/6 native klibs) and all 5 JNI jars locally
./gradlew :languages:java:publishLanguageToMavenLocal
# Same to Maven Central (uses signing + mavenCentral credentials from ~/.gradle/gradle.properties)
./gradlew :languages:java:publishLanguageToMavenCentral

# Build JNI libraries only
./gradlew :languages:java:buildAllJni                          # all 5 platforms (cross-compiled on macOS)
./gradlew :languages:java:buildJni                             # host platform (or -Pjni.os/-Pjni.arch override)
./gradlew :languages:java:buildJniLinuxAarch64                 # one platform task
./gradlew :jni:java-windows-x86_64:publishToMavenLocal         # triggers buildJniWindowsX86_64 if needed
```

On a macOS arm64 host all artifacts for one language can be built locally without GitHub Actions:

- Native klibs for linuxX64/linuxArm64/mingwX64/macosArm64/iosArm64/iosSimulatorArm64 are cross-compiled by
  Kotlin/Native (`kotlin.native.enableKlibsCrossCompilation=true`).
- JNI libraries: `darwin-aarch64` natively; `darwin-x86_64` with clang (`CMAKE_OSX_ARCHITECTURES=x86_64`);
  `linux-x86_64`/`linux-aarch64`/`windows-x86_64` with the Kotlin/Native bundled clang + `ld.lld` cross toolchain
  and `llvm-ar` wrappers. A self-contained JNI include directory (`jni.h` + the target's `jni_md.h`) is generated
  under `build/jni-includes/<os>/` and passed as `JNI_INCLUDE_DIRS` (the CMake template skips `FindJNI` when set).
- The Android AAR still needs the Android SDK + NDK declared in `local.properties`/`ANDROID_HOME`.
- On Linux hosts `linux-x86_64` is native and `linux-aarch64` cross-compiles with `aarch64-linux-gnu-gcc` when
  installed; Windows hosts build `windows-x86_64` natively. macOS/Windows JNI cannot be built from Linux.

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
  resolved at execution time by `konanDistributionDir()` (matching `KotlinCompilerVersion.VERSION` under
  `~/.konan` / `KONAN_DATA_DIR`, so it is downloaded during CI builds and configuration time must not require it).
- JNI builds are split into per-platform tasks (`buildJniDarwinAarch64`, `buildJniDarwinX86_64`,
  `buildJniLinuxX86_64`, `buildJniLinuxAarch64`, `buildJniWindowsX86_64`), each writing to its own
  `build/jni-libs/lib/<os>/<arch>/` output and using its own CMake build dir `.cmake/jni-<suffix>/`. The
  `buildJni` lifecycle task selects the host target or the `-Pjni.os`/`-Pjni.arch` override; `buildAllJni` builds
  all five (cross-compiled on macOS).
- `jni-language`'s `processResources` depends on the language's platform-specific `buildJni<Platform>` task (so
  publishing any `:jni:<lang>-<platform>` artifact triggers the right build without `-P` flags), copies only the
  loadable native library (import libraries `*.a`/`*.lib` are excluded), and fails if no native library was
  packaged; each `buildJni<Platform>` task fails if no native library was installed.
- Cross-compiled JNI (macOS host -> linux/windows) uses wrapper scripts under `build/jni-toolchain/<suffix>/`
  around the Kotlin/Native bundled `clang` and `llvm-ar` (the launcher prints the resolved command to stdout, so
  the wrapper strips the first line), `-DCMAKE_TRY_COMPILE_TARGET_TYPE=STATIC_LIBRARY`, and
  `-DCMAKE_SHARED_LINKER_FLAGS=-fuse-ld=lld`. The CMake template clears `PREFIX` on `WIN32` so MinGW's DLL is
  installed as `ktreesitter-<lang>.dll` (no `lib` prefix, matching `libPath()`), and top-level JNI include flags
  (`JNI_INCLUDE_DIRS`) bypass `find_package(JNI)`.
- JNI tasks install `LIBRARY`, `ARCHIVE` and `RUNTIME` targets to `CMAKE_INSTALL_LIBDIR` (Windows `.dll` is a
  RUNTIME artifact; installing only `ARCHIVE` left Windows jars empty).
- The JVM publication depends only on the five JNI native library artifacts, never on the Kotlin/Native target
  publications (klibs); KMP consumers get native targets through the root `-kmp` artifact's Gradle variants.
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
