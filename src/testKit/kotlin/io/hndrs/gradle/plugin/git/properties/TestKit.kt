package io.hndrs.gradle.plugin.git.properties

import org.gradle.testkit.runner.GradleRunner
import org.gradle.util.GradleVersion

internal fun GradleRunner.withTestBuildArguments(vararg arguments: String): GradleRunner {
    val version = System.getProperty("testGradleVersion")?.let {
        withGradleVersion(it)
        GradleVersion.version(it)
    } ?: GradleVersion.current()
    val isolation = if (version.baseVersion >= GradleVersion.version("9.7.0")) {
        "--isolated-projects"
    } else {
        "-Dorg.gradle.unsafe.isolated-projects=true"
    }
    return withArguments(
        *arguments, isolation, "--configuration-cache", "--configuration-cache-problems=fail",
        "--warning-mode=fail", "--stacktrace"
    )
}
