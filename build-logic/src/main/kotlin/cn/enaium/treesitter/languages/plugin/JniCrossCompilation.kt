package cn.enaium.treesitter.languages.plugin

import java.io.File
import org.jetbrains.kotlin.config.KotlinCompilerVersion

/** One JNI platform artifact: its published suffix, OS/arch and build task. */
data class JniTarget(
    val suffix: String,
    val os: String,
    val arch: String,
    val konanTarget: String,
    val buildTaskName: String,
)

val jniTargets: List<JniTarget> = listOf(
    JniTarget("darwin-aarch64", "macos", "aarch64", "macos_arm64", "buildJniDarwinAarch64"),
    JniTarget("darwin-x86_64", "macos", "x64", "macos_x64", "buildJniDarwinX86_64"),
    JniTarget("linux-x86_64", "linux", "x64", "linux_x64", "buildJniLinuxX86_64"),
    JniTarget("linux-aarch64", "linux", "aarch64", "linux_arm64", "buildJniLinuxAarch64"),
    JniTarget("windows-x86_64", "windows", "x64", "mingw_x64", "buildJniWindowsX86_64"),
)

fun jniTargetForPlatform(platformSuffix: String): JniTarget =
    jniTargets.firstOrNull { it.suffix == platformSuffix }
        ?: error("Unknown JNI platform: $platformSuffix")

fun konanDataDir(): File {
    val env = System.getenv("KONAN_DATA_DIR")
    return if (!env.isNullOrBlank()) File(env)
    else File(System.getProperty("user.home"), ".konan")
}

/**
 * Locates the Kotlin/Native prebuilt distribution matching the Kotlin version
 * used by the build. Multiple distributions may coexist under `~/.konan`
 * (e.g. from other projects), so prefer the version-specific directory and
 * only fall back to the most recent one.
 */
fun konanDistributionDir(): File {
    val root = konanDataDir()
    val version = KotlinCompilerVersion.VERSION
    val candidates = root.listFiles { f ->
        f.isDirectory && f.name.startsWith("kotlin-native-prebuilt")
    }.orEmpty()
    return candidates.firstOrNull { it.name.endsWith("-$version") }
        ?: candidates.maxByOrNull { it.lastModified() }
        ?: error("Kotlin/Native distribution not found under $root")
}

fun shellQuote(value: String): String =
    "'" + value.replace("'", "'\\''") + "'"

fun writeExecutableScript(file: File, content: String): File {
    file.parentFile.mkdirs()
    file.writeText(content)
    file.setExecutable(true)
    return file
}

/**
 * Writes a wrapper script around a Kotlin/Native bundled LLVM tool
 * (`run_konan clang clang <target>` / `run_konan llvm llvm-ar`). The
 * Kotlin/Native launcher echoes the resolved command line to stdout before
 * running the tool; strip that first line so CMake sees only tool output.
 */
fun writeKonanToolWrapper(file: File, konanArgs: List<String>): File {
    val runKonan = File(konanDistributionDir(), "bin/run_konan")
    check(runKonan.isFile) { "Kotlin/Native run_konan not found at $runKonan" }
    val javaExecutable = File(System.getProperty("java.home"), "bin/java")
    val command = (listOf(runKonan.path) + konanArgs).joinToString(" ") { shellQuote(it) }
    return writeExecutableScript(
        file,
        "#!/usr/bin/env bash\n" +
            "set -o pipefail\n" +
            "export JAVACMD=\"\${JAVACMD:-${javaExecutable.path}}\"\n" +
            "$command \"\$@\" | tail -n +2\n",
    )
}

/** CMake `CMAKE_RANLIB` wrapper: `llvm-ar s <archive>`. */
fun writeRanlibWrapper(file: File, arWrapper: File): File =
    writeExecutableScript(
        file,
        "#!/usr/bin/env bash\n" +
            "exec ${shellQuote(arWrapper.path)} s \"\$@\"\n",
    )
