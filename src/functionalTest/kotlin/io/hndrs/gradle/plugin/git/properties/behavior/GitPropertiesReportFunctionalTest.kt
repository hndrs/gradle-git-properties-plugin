package io.hndrs.gradle.plugin.git.properties.behavior

import io.hndrs.gradle.plugin.git.properties.GENERATED
import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.commitChange
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.git
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.properties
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
    "shows excluded values without generating the file" {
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
            git("config", "user.name", "Private Builder")
            git("config", "user.email", "private@example.org")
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
                this shouldContain "git.commit.id ${commit.name}\n"
                this shouldContain "git.branch main\n"
                this shouldContain "git.closest.tag.name v1 [excluded]"
                this shouldContain "git.tags [missing] [excluded]"
                this shouldContain "git.build.user.name Private Builder [excluded]"
                this shouldContain "git.build.user.email private@example.org [excluded]"
                this shouldContain "git.commit.user.name Developer [excluded]"
                this shouldContain "git.commit.user.email dev@example.org [excluded]"
                this shouldContain "git.commit.message.short Subject [excluded]"
                this shouldContain "git.remote.origin.url https://example.org/private-repository [excluded]"
            }
        }
    }

    "lists every generated key and leaves the original values in the file" {
        withProject {
            initialCommit()
            git("tag", "v1")
            git("tag", "stable")
            git("config", "user.name", "Private Builder")
            git("config", "user.email", "private@example.org")
            git("remote", "add", "origin", "https://user:secret@example.org/private-repository?token=hidden")
            runner(TASK).build()
            val original = properties()
            original.size shouldBe 17

            val output = runner("gitPropertiesReport").build().output
            val rows = output.lineSequence().map { it.trim() }.filter { it.startsWith("git.") }
                .associate { it.substringBefore(' ') to it.substringAfter(' ').trim() }
            assertSoftly {
                rows shouldBe original.stringPropertyNames().associateWith { original.getProperty(it) }
                rows["git.remote.origin.url"] shouldBe "https://example.org/private-repository"
                output shouldNotContain "secret"
                output shouldNotContain "token=hidden"
                properties() shouldBe original
            }
        }
    }

    "shows the full commit message on one line and escapes control characters" {
        withProject {
            initialCommit()
            git("commit", "--allow-empty", "-m", "Résumé", "-m", "Details\u001b[0m")
            val output = runner("gitPropertiesReport").build().output
            output shouldContain "Résumé\\n\\nDetails\\u001b[0m"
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
                this shouldContain "git.remote.origin.url [missing]"
                this shouldContain "git.commit.user.email dev@example.org"
                this shouldNotContain "[excluded]"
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
            result.output shouldContain "[unavailable]"
            file.readText() shouldBe "existing"
        }
    }
})
