package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

class CommitIdAbbrevLengthFunctionalTest : StringSpec({
    val length = "commitIdAbbrevLength.set(providers.environmentVariable('ABBREV_LENGTH').map { it.toInteger() })"

    "changing the length updates only the abbreviation and restores the correct cached output" {
        withProject {
            configure("gitProperties { $length }")
            val commit = repository().use { repo ->
                repo.commitChange()
                repo.tag().setName("v1").setAnnotated(false).call()
                repo.commitChange()
            }
            val short = mapOf("ABBREV_LENGTH" to "2")
            runner(TASK, environment = short).build()
            val original = properties().toMap()
            original["git.commit.id.abbrev"] shouldBe commit.name.take(2)
            original["git.commit.id.describe"] shouldBe git("describe", "--tags", "HEAD")

            val changed = runner(TASK, environment = mapOf("ABBREV_LENGTH" to "40")).build()
            changed.output shouldContain "Configuration cache entry reused"
            changed.task(":$TASK")?.outcome shouldBe SUCCESS
            properties().toMap() shouldBe original + ("git.commit.id.abbrev" to commit.name)

            val restored = runner(TASK, environment = short).build()
            restored.task(":$TASK")?.outcome shouldBe FROM_CACHE
            properties().toMap() shouldBe original
        }
    }

    "the length does not affect the cache key when the abbreviation is excluded" {
        withProject {
            configure("gitProperties { $length; excludeKeys.add('git.commit.id.abbrev') }")
            repository().use { it.commitChange() }
            runner(TASK, environment = mapOf("ABBREV_LENGTH" to "7")).build()
            val changed = runner(TASK, environment = mapOf("ABBREV_LENGTH" to "12")).build()
            changed.output shouldContain "Configuration cache entry reused"
            changed.task(":$TASK")?.outcome shouldBe UP_TO_DATE
            properties()["git.commit.id.abbrev"] shouldBe null
        }
    }

    for (invalid in listOf(1, 41)) {
        "rejects abbreviation length $invalid even with --continue-on-error" {
            withProject {
                configure("gitProperties { commitIdAbbrevLength.set($invalid) }")
                val failed = runner(TASK, "--continue-on-error").buildAndFail()
                failed.output shouldContain "commitIdAbbrevLength must be between 2 and 40"
            }
        }
    }
})
