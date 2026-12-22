package io.hndrs.gradle.plugin.git.properties.cache

import io.hndrs.gradle.plugin.git.properties.TASK
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.TaskOutcome

internal const val ABBREV_LENGTH_OPTION =
    "commitIdAbbrevLength.set(providers.environmentVariable('ABBREV_LENGTH').map { it.toInteger() })"

internal fun BuildResult.assertConfigurationCacheReused(expected: TaskOutcome, taskPath: String = ":$TASK") {
    assertSoftly(this) {
        output shouldContain "Configuration cache entry reused"
        withClue("Task outcome for $taskPath") {
            task(taskPath)?.outcome shouldBe expected
        }
    }
}
