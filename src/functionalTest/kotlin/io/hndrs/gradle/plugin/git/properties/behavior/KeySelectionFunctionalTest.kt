package io.hndrs.gradle.plugin.git.properties.behavior

import io.hndrs.gradle.plugin.git.properties.GENERATED
import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.properties
import io.hndrs.gradle.plugin.git.properties.repository
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.datatest.withData
import io.kotest.matchers.maps.shouldContainKey
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class KeySelectionFunctionalTest : StringSpec({
    "an allowlist skips the commit lookup when only the branch is requested" {
        withProject {
            configure("gitProperties { includeKeys.add('git.branch'); branchName.set('release') }")
            repository().close()
            runner(TASK).build()
            properties().toMap() shouldBe mapOf("git.branch" to "release")
        }
    }

    "exclusions alone remove only the specified keys from the defaults" {
        withProject {
            initialCommit()
            runner(TASK).build()
            val defaults = properties().toMap()
            defaults shouldContainKey "git.build.host"
            configure("gitProperties { excludeKeys.add('git.build.host') }")
            runner(TASK).build()
            properties().toMap() shouldBe defaults - "git.build.host"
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
            initialCommit()
            runner(TASK).build()
            resolve(GENERATED).readText() shouldBe ""
        }
    }

    withData(
        nameFn = { "rejects unknown keys in $it even with continueOnError enabled" },
        "includeKeys", "excludeKeys"
    ) { option ->
        withProject {
            configure("gitProperties { $option.add('git.commit.typo'); continueOnError.set(true) }")
            val failure = runner(TASK).buildAndFail()
            assertSoftly(failure.output) {
                this shouldContain "Unknown git.properties keys"
                this shouldContain "git.commit.typo"
            }
        }
    }
})
