package io.hndrs.gradle.plugin.git.properties.behavior

import io.hndrs.gradle.plugin.git.properties.GENERATED
import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.commitChange
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.git
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.repository
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.file.shouldNotExist
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

class GitPropertiesReportFunctionalTest : StringSpec({
    "reports the checkout and effective selection without generating or printing private properties" {
        withProject {
            configure("""
                gitProperties {
                    includeInResources.set(false)
                    commitIdAbbrevLength.set(12)
                    includeKeys.addAll('git.commit.id', 'git.branch', 'git.build.host')
                    excludeKeys.add('git.build.host')
                }
            """.trimIndent())
            val commit = repository().use { git ->
                git.commitChange()
                git.tag().setName("v1").setAnnotated(false).call()
                git.commitChange()
            }
            git("remote", "add", "origin", "https://example.org/private-repository")
            val result = runner("gitPropertiesReport").build()
            result.task(":$TASK") shouldBe null
            resolve(GENERATED).shouldNotExist()
            assertSoftly(result.output.replace(Regex(" +"), " ")) {
                this shouldContain "Branch main"
                this shouldContain "Source Local Git branch"
                this shouldContain "Commit ${commit.name.take(12)}"
                this shouldContain "Closest tag v1"
                this shouldContain "Commits since tag 1"
                this shouldContain "Include in resources false"
                this shouldContain "Abbreviation length 12"
                this shouldContain "Selected 2 of 17"
                this shouldContain "Selected keys git.branch, git.commit.id"
                this shouldContain "Excluded git.build.host"
                this shouldNotContain "private-repository"
                this shouldNotContain "dev@example.org"
            }
        }
    }

    "the extension overrides CI and an untagged checkout has no distance" {
        withProject {
            configure("gitProperties { branchName.set('release') }")
            initialCommit()
            val ci = mapOf("GITHUB_ACTIONS" to "true", "GITHUB_HEAD_REF" to "feature")
            val output = runner("gitPropertiesReport", environment = ci).build().output
            assertSoftly(output.replace(Regex(" +"), " ")) {
                this shouldContain "Branch release"
                this shouldContain "Source gitProperties.branchName"
                this shouldContain "Closest tag None"
                this shouldNotContain "Commits since tag"
                this shouldContain "Selected 17 of 17"
            }
        }
    }

    "a detached checkout without a CI ref reports the full commit as its branch" {
        withProject {
            val commit = initialCommit()
            git("checkout", "--detach")
            val result = runner("gitPropertiesReport").build()
            assertSoftly(result.output.replace(Regex(" +"), " ")) {
                this shouldContain "Branch ${commit.name}"
                this shouldContain "Source Detached HEAD"
            }
        }
    }

    "a missing checkout respects continueOnError and leaves existing output untouched" {
        withProject {
            val file = resolve(GENERATED)
            file.parentFile.mkdirs()
            file.writeText("existing")
            runner("gitPropertiesReport").buildAndFail().output shouldContain "Cannot read Git metadata"
            configure("gitProperties { continueOnError.set(true) }")
            val result = runner("gitPropertiesReport").build()
            result.output shouldContain "Unavailable"
            file.readText() shouldBe "existing"
        }
    }
})
