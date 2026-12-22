package io.hndrs.gradle.plugin.git.properties.cache

import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.commitChange
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.properties
import io.hndrs.gradle.plugin.git.properties.repository
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

class IsolatedProjectsBuildCacheFunctionalTest : StringSpec({
    "parallel subprojects reuse their own settings and refresh resources after a root commit" {
        withProject {
            resolve("settings.gradle").appendText("\ninclude 'api', 'worker'\n")
            resolve("build.gradle").writeText("")
            val modules = mapOf("api" to 7, "worker" to 12)
            for ((name, length) in modules) {
                resolve(name).apply {
                    mkdirs()
                    configure("""
                        apply plugin: 'java'
                        gitProperties {
                            includeKeys.addAll('git.commit.id', 'git.commit.id.abbrev')
                            commitIdAbbrevLength.set($length)
                        }
                    """.trimIndent())
                }
            }

            val gradle = runner(":api:processResources", ":worker:processResources", "--parallel", "--max-workers=2")
            fun buildAndCheckResources(commit: String, expected: TaskOutcome) {
                val result = gradle.build()
                result.output shouldContain "Configuration cache entry reused"
                for ((name, length) in modules) {
                    withClue("Project $name at $commit") {
                        val resource = resolve(name).properties("build/resources/main/git.properties")
                        assertSoftly {
                            result.task(":$name:$TASK")?.outcome shouldBe expected
                            resource.toMap() shouldBe mapOf(
                                "git.commit.id" to commit,
                                "git.commit.id.abbrev" to commit.take(length)
                            )
                        }
                    }
                }
            }

            repository().use { git ->
                val first = git.commitChange()
                gradle.build()
                buildAndCheckResources(first.name, UP_TO_DATE)

                modules.keys.forEach { resolve("$it/build").deleteRecursively() }
                buildAndCheckResources(first.name, FROM_CACHE)

                val next = git.commitChange()
                buildAndCheckResources(next.name, SUCCESS)
            }
        }
    }
})
