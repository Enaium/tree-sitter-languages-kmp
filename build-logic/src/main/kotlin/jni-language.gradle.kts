@file:Suppress("DEPRECATION")

import cn.enaium.treesitter.languages.plugin.jniTargetForPlatform
import org.gradle.api.tasks.Copy

/**
 * Convention for the dynamically generated per-language per-platform JNI
 * projects (`build/jni-modules/<lang>-<platform>`, registered in settings).
 *
 * Each is a plain java-library whose `maven` publication is created by
 * com.vanniktech.maven.publish from `components.java`; the native library
 * that `:languages:<lang>:buildJni<Platform>` built for this project's
 * platform rides in `src/main/resources/lib/<os>/<arch>/` via
 * processResources and lands in the jar as
 * `lib/<os>/<arch>/libktreesitter-<lang>.<ext>`.
 *
 * Coordinates: cn.enaium.treesitter:treesitter-languages-<lang>-kmp-jni-<platform>
 * Version: <kmp-version>-fixed.<grammar-version> (mirrors the language module).
 */
plugins {
    `java-library`
    id("com.vanniktech.maven.publish")
}

val knownPlatforms = listOf(
    "darwin-aarch64", "darwin-x86_64",
    "linux-x86_64", "linux-aarch64", "windows-x86_64",
)

val platform: String = knownPlatforms.firstOrNull { name.endsWith("-$it") }
    ?: error("Unknown JNI platform module: $name")
val langName: String = name.removeSuffix("-$platform")
val jniTarget = jniTargetForPlatform(platform)

val (jniOs, jniArch) = when (platform) {
    "darwin-aarch64" -> "macos" to "aarch64"
    "darwin-x86_64" -> "macos" to "x64"
    "linux-x86_64" -> "linux" to "x64"
    "linux-aarch64" -> "linux" to "aarch64"
    "windows-x86_64" -> "windows" to "x64"
    else -> error("Unknown JNI platform: $platform")
}

group = "cn.enaium.treesitter"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

// Version mirrors the language module (kmp version + grammar repository tag).
// Resolved directly from the submodule so it does not depend on the
// evaluation order of the language project.
val grammarDir = rootProject.layout.projectDirectory.dir("languages/$langName/tree-sitter-$langName").asFile
val grammarTag: String =
    cn.enaium.treesitter.languages.plugin.resolveGrammarVersion(grammarDir)
        ?: error("Cannot determine version for grammar $langName (no version tag and no package.json version)")
// Independent per-language KMP version (kmp.version.<lang>), default 1.0.0.
val kmpVersion: String = (findProperty("kmp.version.$langName") as String?) ?: "1.0.0"
val publishVersion: String = "$kmpVersion-fixed.$grammarTag"
version = publishVersion

val langJniLibs = rootProject.layout.projectDirectory.dir("languages/$langName/build/jni-libs")

tasks.named<Copy>("processResources") {
    dependsOn(":languages:$langName:${jniTarget.buildTaskName}")
    from(langJniLibs) {
        include("lib/$jniOs/$jniArch/*")
        // Windows shared targets also install an import library
        // (.dll.a/.lib); only the loadable native library belongs in the jar.
        exclude("lib/$jniOs/$jniArch/*.a", "lib/$jniOs/$jniArch/*.lib")
    }
    doLast {
        // Never ship an empty jar: the native library must be present.
        val copied = destinationDir.listFiles()
            ?.flatMap { it.walkTopDown().filter { f -> f.isFile }.toList() }
            .orEmpty()
        check(copied.any { it.name.contains("ktreesitter-$langName") }) {
            "No native library for $langName on $jniOs/$jniArch found; refusing to package an empty jar"
        }
    }
}

mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    signAllPublications()
    coordinates(
        "cn.enaium.treesitter",
        "treesitter-languages-$langName-kmp-jni-$platform",
        publishVersion,
    )
    pom {
        name = "tree-sitter-$langName JNI library for $platform"
        description = "Prebuilt JNI shared library for the tree-sitter $langName grammar on $jniOs/$jniArch."
        url = "https://github.com/Enaium/tree-sitter-languages-kmp"
        licenses {
            license {
                name = "MIT License"
                url = "https://spdx.org/licenses/MIT.html"
            }
        }
        developers {
            developer {
                id = "enaium"
                name = "Enaium"
                url = "https://github.com/Enaium"
            }
        }
        scm {
            url = "https://github.com/Enaium/tree-sitter-languages-kmp"
            connection = "scm:git:git@github.com:Enaium/tree-sitter-languages-kmp.git"
            developerConnection = "scm:git:git@github.com:Enaium/tree-sitter-languages-kmp.git"
        }
    }
}