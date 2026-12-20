# tree-sitter-languages-kmp

![](https://img.cdn1.vip/i/6aa3d4ccbcb99_1789121740.webp)

Kotlin Multiplatform bindings to 34 Tree-sitter grammars, built on the published
[KTreeSitter](https://github.com/tree-sitter/kotlin-tree-sitter) core (`io.github.tree-sitter:ktreesitter`).

## Modules

| Module | Grammar | Published |
|---|---|---|
| `languages/agda` | tree-sitter-agda v1.3.3 | 1.0.3-fixed.1.3.3 |
| `languages/bash` | tree-sitter-bash v0.25.1 | 1.0.3-fixed.0.25.1 |
| `languages/c` | tree-sitter-c v0.24.1 | 1.0.3-fixed.0.24.1 |
| `languages/c-sharp` | tree-sitter-c-sharp v0.23.1 | 1.0.3-fixed.0.23.1 |
| `languages/cpp` | tree-sitter-cpp v0.23.4 | 1.0.3-fixed.0.23.4 |
| `languages/css` | tree-sitter-css v0.25.0 | 1.0.3-fixed.0.25.0 |
| `languages/embedded-template` | tree-sitter-embedded-template v0.25.0 | 1.0.3-fixed.0.25.0 |
| `languages/go` | tree-sitter-go v0.25.0 | 1.0.3-fixed.0.25.0 |
| `languages/haskell` | tree-sitter-haskell v0.23.1 | 1.0.3-fixed.0.23.1 |
| `languages/html` | tree-sitter-html v0.23.2 | 1.0.3-fixed.0.23.2 |
| `languages/java` | tree-sitter-java v0.23.5 | 1.0.3-fixed.0.23.5 |
| `languages/javascript` | tree-sitter-javascript v0.25.0 | 1.0.3-fixed.0.25.0 |
| `languages/json` | tree-sitter-json v0.24.8 | 1.0.3-fixed.0.24.8 |
| `languages/julia` | tree-sitter-julia v0.25.0 | 1.0.3-fixed.0.25.0 |
| `languages/ocaml` | tree-sitter-ocaml v0.23.2 (grammars/ocaml) | 1.0.3-fixed.0.23.2 |
| `languages/php` | tree-sitter-php v0.24.2 (php/src) | 1.0.3-fixed.0.24.2 |
| `languages/python` | tree-sitter-python v0.25.0 | 1.0.3-fixed.0.25.0 |
| `languages/regex` | tree-sitter-regex v0.25.0 | 1.0.3-fixed.0.25.0 |
| `languages/ruby` | tree-sitter-ruby v0.23.1 | 1.0.3-fixed.0.23.1 |
| `languages/rust` | tree-sitter-rust v0.24.0 | 1.0.3-fixed.0.24.0 |
| `languages/scala` | tree-sitter-scala v0.24.0 | 1.0.3-fixed.0.24.0 |
| `languages/diff` | tree-sitter-diff v0.2.0 | 1.0.3-fixed.0.2.0 |
| `languages/glsl` | tree-sitter-glsl v0.2.0 | 1.0.3-fixed.0.2.0 |
| `languages/kotlin` | tree-sitter-kotlin 0.3.8 | 1.0.3-fixed.0.3.8 |
| `languages/lua` | tree-sitter-lua v0.5.0 | 1.0.3-fixed.0.5.0 |
| `languages/markdown` | tree-sitter-markdown v0.5.3 | 1.0.3-fixed.0.5.3 |
| `languages/properties` | tree-sitter-properties v0.3.0 | 1.0.3-fixed.0.3.0 |
| `languages/smali` | tree-sitter-smali 1.0.0 (tag `stable`) | 1.0.3-fixed.1.0.0 |
| `languages/toml` | tree-sitter-toml v0.7.0 | 1.0.3-fixed.0.7.0 |
| `languages/xml` | tree-sitter-xml v0.7.0 (xml/src) | 1.0.3-fixed.0.7.0 |
| `languages/yaml` | tree-sitter-yaml v0.7.2 | 1.0.3-fixed.0.7.2 |
| `languages/tsx` | tree-sitter-typescript v0.23.2 (tsx/src) | 1.0.3-fixed.0.23.2 |
| `languages/typescript` | tree-sitter-typescript v0.23.2 (typescript/src) | 1.0.3-fixed.0.23.2 |
| `languages/verilog` | tree-sitter-verilog v1.0.3 | 1.0.3-fixed.1.0.3 |

## Supported platforms

Every language module targets:

- **JVM** — native grammar compiled to a JNI shared library (CMake), loaded from jar resources
- **Android** — native grammar compiled with the NDK toolchain (arm64-v8a, armeabi-v7a, x86_64)
- **Kotlin/Native** — `linuxX64`, `linuxArm64`, `mingwX64`, `macosX64`, `macosArm64`, `iosArm64`, `iosSimulatorArm64`

## Usage

```kotlin
// build.gradle.kts
repositories { mavenLocal(); mavenCentral() }

dependencies {
    implementation("io.github.tree-sitter:ktreesitter:0.25.1")
    implementation("cn.enaium.treesitter:treesitter-languages-java-kmp-jvm:1.0.3-fixed.0.23.5")
}
```

```kotlin
import io.github.treesitter.ktreesitter.Language
import io.github.treesitter.ktreesitter.Parser
import cn.enaium.treesitter.languages.java.TreeSitterJava

val language = Language(TreeSitterJava.language())
val parser = Parser(language)
val tree = parser.parse("class A { int x; }")
println(tree.rootNode.type) // program
```

## Example playground

`example/` is a Compose Multiplatform port of the
[tree-sitter playground](https://tree-sitter.github.io/tree-sitter/7-playground.html):

- language dropdown (all 34 grammars)
- query input with options (highlight matches / show only matches / case sensitive)
- source editor with query-match highlighting and node-selection highlighting
- collapsible syntax tree panel showing every parsed node with byte ranges and text

Targets: desktop (JVM), Android, iOS, macOS. Run with `./gradlew :example:run` (desktop).
