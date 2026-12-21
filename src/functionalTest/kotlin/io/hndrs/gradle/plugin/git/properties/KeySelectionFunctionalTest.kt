package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

class KeySelectionFunctionalTest : StringSpec({
    "an allowlist skips the commit lookup when only the branch is requested" {
        withProject {
            configure("gitProperties { includeKeys.add('git.branch') }")
            repository().close()
            runner(TASK, "--branch-name=release").build()
            properties().toMap() shouldBe mapOf("git.branch" to "release")
        }
    }

    "exclusions alone remove only the specified keys from the defaults" {
        withProject {
            repository().use { it.commitChange() }
            runner(TASK).build()
            val defaults = properties().toMap()
            defaults.containsKey("git.build.host") shouldBe true
            configure("gitProperties { excludeKeys.add('git.build.host') }")
            runner(TASK).build()
            properties().toMap() shouldBe defaults - "git.build.host"
        }
    }

    "provider-backed selection can change when reusing the configuration cache" {
        withProject {
            configure("gitProperties { includeKeys.add(providers.environmentVariable('SELECTED_KEY')) }")
            val commit = repository().use { it.commitChange() }
            runner(TASK, environment = mapOf("SELECTED_KEY" to "git.commit.id")).build()
            properties().toMap() shouldBe mapOf("git.commit.id" to commit.name)

            val changed = runner(TASK, environment = mapOf("SELECTED_KEY" to "git.branch")).build()
            changed.output shouldContain "Configuration cache entry reused"
            properties().toMap() shouldBe mapOf("git.branch" to "main")
        }
    }

    "excluding all requested keys leaves an empty file" {
        withProject {
            configure("""
                gitProperties {
                    includeKeys.add('git.commit.id')
                    excludeKeys.add('git.commit.id')
                }
            """.trimIndent())
            repository().use { it.commitChange() }
            runner(TASK).build()
            resolve(GENERATED).readText() shouldBe ""
        }
    }

    "only selected metadata affects up-to-date checks and cache reuse" {
        withProject {
            configure("""
                gitProperties {
                    includeKeys.addAll('git.branch', 'git.commit.id.abbrev')
                    excludeKeys.add('git.branch')
                }
            """.trimIndent())
            repository().use { git ->
                val first = git.commitChange()
                runner(TASK).build()
                val ci = mapOf("CI" to "true", "GITHUB_REF_NAME" to "feature")
                val unchanged = runner(TASK, environment = ci).build()
                unchanged.output shouldContain "Configuration cache entry reused"
                unchanged.task(":$TASK")?.outcome shouldBe UP_TO_DATE

                resolve("build").deleteRecursively()
                runner(TASK, environment = ci).build().task(":$TASK")?.outcome shouldBe FROM_CACHE
                properties().toMap() shouldBe mapOf("git.commit.id.abbrev" to first.name.take(7))

                val next = git.commitChange()
                runner(TASK, environment = ci).build().task(":$TASK")?.outcome shouldBe SUCCESS
                properties().toMap() shouldBe mapOf("git.commit.id.abbrev" to next.name.take(7))
            }
        }
    }

    for (option in listOf("includeKeys", "excludeKeys")) {
        "unknown $option fail even with --continue-on-error" {
            withProject {
                configure("gitProperties { $option.add('git.commit.typo') }")
                val failure = runner(TASK, "--continue-on-error").buildAndFail()
                failure.output shouldContain "Unknown git.properties keys"
                failure.output shouldContain "git.commit.typo"
            }
        }
    }
})
