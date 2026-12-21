package io.hndrs.gradle.plugin.git.properties

import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.PersonIdent
import org.gradle.testkit.runner.GradleRunner
import java.io.File
import java.util.Properties
import kotlin.io.path.createTempDirectory

internal const val TASK = "generateGitProperties"
internal const val GENERATED = "build/generated/resources/git/git.properties"

internal fun withProject(test: File.() -> Unit) {
    val directory = createTempDirectory("git-properties-").toFile()
    try {
        directory.resolve("settings.gradle").writeText("""
            plugins { id 'jacoco-testkit-coverage' }
            rootProject.name = 'app'
            buildCache { local { directory = file('cache') } }
        """.trimIndent())
        directory.configure()
        directory.test()
    } finally {
        directory.deleteRecursively()
    }
}

internal fun File.configure(extra: String = "") {
    resolve("build.gradle").writeText("""
        plugins { id 'io.hndrs.git-properties' }
        $extra
    """.trimIndent())
}

internal fun File.runner(
    vararg tasks: String,
    environment: Map<String, String> = emptyMap(),
    buildCache: Boolean = true
): GradleRunner {
    val ci = setOf(
        "GITLAB_CI", "CI_COMMIT_REF_NAME", "CI", "GITHUB_ACTIONS", "GITHUB_HEAD_REF", "GITHUB_REF_NAME",
        "TRAVIS", "TRAVIS_BRANCH", "BRANCH_OVERRIDE"
    )
    return GradleRunner.create()
        .withProjectDir(this)
        .withEnvironment(System.getenv() - ci + environment)
        .withPluginClasspath()
        .apply { System.getProperty("testGradleVersion")?.let { withGradleVersion(it) } }
        .withArguments(
            *tasks,
            if (buildCache) "--build-cache" else "--no-build-cache",
            "--configuration-cache", "--configuration-cache-problems=fail",
            "-Dorg.gradle.unsafe.isolated-projects=true", "--stacktrace"
        )
}

internal fun File.properties(path: String = GENERATED): Properties =
    resolve(path).inputStream().use { Properties().apply { load(it) } }

internal fun File.repository(): Git = Git.init().setInitialBranch("main").setDirectory(this).call()

internal val author = PersonIdent("Developer", "dev@example.org")

internal fun Git.commitChange() = commit().setAllowEmpty(true).setSign(false)
    .setAuthor(author).setCommitter(author).setMessage("Subject").call()

internal fun File.git(vararg args: String) = command(
    "git", "-c", "user.name=Tester", "-c", "user.email=test@example.org", "-c", "commit.gpgSign=false", *args
)

internal fun File.command(vararg args: String): String {
    val process = ProcessBuilder(*args).directory(this).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    check(process.waitFor() == 0) { output }
    return output.trim()
}
