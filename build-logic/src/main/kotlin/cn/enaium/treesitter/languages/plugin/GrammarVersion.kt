package cn.enaium.treesitter.languages.plugin

import java.io.File

/**
 * Resolves the grammar version of the repository at [grammarDir]: the nearest
 * version-like tag reachable from HEAD (`v1.2.3` or `1.2.3`), falling back to
 * the `version` field of `package.json` for repositories without version tags.
 * Non-version tags such as `stable` or prereleases are ignored.
 *
 * CI checks submodules out shallow without tags, so when no version tag is
 * found locally the submodule is unshallowed and tags are fetched before
 * retrying.
 */
fun resolveGrammarVersion(grammarDir: File): String? {
    fun run(vararg args: String): Pair<Int, String> {
        val process = ProcessBuilder(*args).directory(grammarDir).start()
        val out = process.inputStream.bufferedReader().readText().trim()
        return process.waitFor() to out
    }

    fun versionTag(): String? {
        for (pattern in listOf("v[0-9]*", "[0-9]*")) {
            val (code, tag) = run(
                "git", "describe", "--tags", "--abbrev=0",
                "--match", pattern, "--exclude", "*-*",
            )
            if (code == 0 && Regex("^v?[0-9]+(\\.[0-9]+)*$").matches(tag)) {
                return tag.removePrefix("v")
            }
        }
        return null
    }

    versionTag()?.let { return it }
    run("git", "fetch", "--unshallow", "--tags", "--quiet", "origin")
    versionTag()?.let { return it }

    val pkg = File(grammarDir, "package.json")
    if (pkg.isFile) {
        val match = Regex("\"version\"\\s*:\\s*\"([^\"]+)\"").find(pkg.readText())
        if (match != null) return match.groupValues[1]
    }
    return null
}
