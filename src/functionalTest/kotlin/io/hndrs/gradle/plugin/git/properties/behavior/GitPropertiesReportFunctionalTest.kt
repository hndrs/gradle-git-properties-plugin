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
                this shouldContain "git.commit.id included ${commit.name}\n"
                this shouldContain "git.branch included main\n"
                this shouldContain "git.closest.tag.name excluded v1"
                this shouldContain "git.tags excluded [missing]"
                this shouldContain "git.build.user.name excluded Private Builder"
                this shouldContain "git.build.user.email excluded private@example.org"
                this shouldContain "git.commit.user.name excluded Developer"
                this shouldContain "git.commit.user.email excluded dev@example.org"
                this shouldContain "git.commit.message.short excluded Subject"
                this shouldContain "git.remote.origin.url excluded https://example.org/private-repository"
            }
        }
    }

    "lists every generated key and leaves the original values in the file" {
        withProject {
            initialCommit()
            git("tag", "--no-sign", "v1")
            git("tag", "--no-sign", "stable")
            git("config", "user.name", "Private Builder")
            git("config", "user.email", "private@example.org")
            git("remote", "add", "origin", "https://user:secret@example.org/private-repository?token=hidden")
            runner(TASK).build()
            val original = properties()
            original.size shouldBe 17

            val output = runner("gitPropertiesReport").build().output
            val rows = output.lineSequence().map { it.trim() }.filter { it.startsWith("git.") }
                .associate { row ->
                    val (key, status, value) = row.split(Regex(" +"), limit = 3)
                    status shouldBe "included"
                    key to value
                }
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
            git("commit", "--allow-empty", "-m", "Résumé", "-m", "Details\u001b[0m literal\\n")
            val output = runner("gitPropertiesReport").build().output
            output shouldContain "Résumé\\n\\nDetails\\u001b[0m literal\\\\n"
        }
    }

    "quiet mode keeps selection separate from a commit message ending in a status marker" {
        withProject {
            initialCommit()
            git("commit", "--allow-empty", "-m", "Release [excluded]")
            val result = runner("-q", "gitPropertiesReport").build()
            result.output.replace(Regex(" +"), " ") shouldContain
                "git.commit.message.short included Release [excluded]"
        }
    }

    "a task override skips an unusable extension provider" {
        withProject {
            initialCommit()
            configure("""
                gitProperties {
                    branchName.set(providers.environmentVariable('BRANCH_OVERRIDE').map {
                        throw new GradleException('unused extension')
                    })
                }
                tasks.named('generateGitProperties') { branchName.set('release') }
            """.trimIndent())
            val env = mapOf("BRANCH_OVERRIDE" to "unused")
            val result = runner("gitPropertiesReport", environment = env).build()
            assertSoftly(result.output.replace(Regex(" +"), " ")) {
                this shouldContain "Branch release"
                this shouldContain "Source Configured branch"
            }
        }
    }

    "the command line wins even when the report is requested first" {
        withProject {
            initialCommit()
            configure("gitProperties { branchName.set('configured') }")
            val result = runner("gitPropertiesReport", TASK, "--branch-name=release").build()
            properties()["git.branch"] shouldBe "release"
            assertSoftly(result.output.replace(Regex(" +"), " ")) {
                this shouldContain "Branch release"
                this shouldContain "Source --branch-name"
            }
        }
    }

    "a blank command line override leaves the detected branch source intact" {
        withProject {
            initialCommit()
            val env = mapOf("GITHUB_ACTIONS" to "true", "GITHUB_HEAD_REF" to "topic")
            val result = runner(TASK, "--branch-name= ", "gitPropertiesReport", environment = env).build()
            assertSoftly(result.output.replace(Regex(" +"), " ")) {
                this shouldContain "Branch topic"
                this shouldContain "Source GitHub Actions (GITHUB_HEAD_REF)"
            }
        }
    }

    "uses generation task settings without running generation" {
        withProject {
            val commit = initialCommit()
            configure("""
                tasks.named('generateGitProperties') {
                    branchName.set('task-branch')
                    includeKeys.set(['git.branch', 'git.commit.id.abbrev'])
                    excludeKeys.add('git.branch')
                    commitIdAbbrevLength.set(10)
                }
            """.trimIndent())
            val result = runner("gitPropertiesReport").build()
            result.task(":$TASK") shouldBe null
            assertSoftly(result.output.replace(Regex(" +"), " ")) {
                this shouldContain "Source Configured branch"
                this shouldContain "git.branch excluded task-branch"
                this shouldContain "Commit ${commit.name.take(10)}"
                this shouldContain "Selected 1 of 17"
            }
        }
    }

    "a broken tag leaves independent values available in the report" {
        withProject {
            val commit = initialCommit()
            resolve(".git/refs/tags/broken").writeText("1".repeat(40) + "\n")
            configure("""
                gitProperties {
                    includeKeys.addAll('git.branch', 'git.commit.id')
                }
            """.trimIndent())
            val result = runner(TASK, "gitPropertiesReport").build()
            properties()["git.commit.id"] shouldBe commit.name
            assertSoftly(result.output.replace(Regex(" +"), " ")) {
                this shouldContain "git.branch included main"
                this shouldContain "git.commit.id included ${commit.name}"
                this shouldContain "git.tags excluded [unavailable]"
            }
        }
    }

    "generic CI fallback identifies the variable without claiming GitHub Actions" {
        withProject {
            initialCommit()
            val ci = mapOf("CI" to "true", "GITHUB_REF_NAME" to "feature")
            val output = runner("gitPropertiesReport", environment = ci).build().output
            output shouldContain "Generic CI (GITHUB_REF_NAME)"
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
                this shouldContain "Source Configured branch"
                this shouldContain "Closest tag None"
                this shouldNotContain "Commits since tag"
                this shouldContain "Selected 17 of 17"
                this shouldContain "git.remote.origin.url included [missing]"
                this shouldContain "git.commit.user.email included dev@example.org"
                this shouldNotContain " excluded "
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
