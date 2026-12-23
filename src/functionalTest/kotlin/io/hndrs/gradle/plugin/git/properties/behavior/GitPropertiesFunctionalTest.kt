package io.hndrs.gradle.plugin.git.properties.behavior

import io.hndrs.gradle.plugin.git.properties.GENERATED
import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.command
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
import org.eclipse.jgit.lib.PersonIdent
import org.gradle.testkit.runner.TaskOutcome.FAILED
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import java.time.Instant
import java.time.ZoneOffset

class GitPropertiesFunctionalTest : StringSpec({
    "help leaves the Git task unconfigured even when Java is applied" {
        withProject {
            configure("""
                apply plugin: 'java'
                tasks.named('$TASK') {
                    throw new GradleException('Unexpected Git task configuration')
                }
            """.trimIndent())

            runner("help").build().task(":$TASK") shouldBe null
        }
    }

    "generates properties from the current commit" {
        withProject {
            val commit = initialCommit()
            runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
            properties()["git.commit.id"] shouldBe commit.name
        }
    }

    "git.commit.time preserves the first second beyond the signed 32-bit timestamp range" {
        withProject {
            val timestamp = Instant.parse("2038-01-19T03:14:08Z")
            val committer = PersonIdent("Builder", "builder@example.org", timestamp, ZoneOffset.ofHours(2))
            repository().use { git ->
                git.commit().setAuthor("Developer", "dev@example.org").setCommitter(committer)
                    .setAllowEmpty(true).setSign(false).setMessage("Future commit").call()
            }

            runner(TASK).build()
            properties()["git.commit.time"] shouldBe timestamp.toString()
        }
    }

    "a manually registered task defaults to a seven-character commit ID" {
        withProject {
            val commit = initialCommit()
            configure("""
                gitProperties { commitIdAbbrevLength.set(12) }
                tasks.register('extraGit', io.hndrs.gradle.plugin.git.properties.GenerateGitPropertiesTask) {
                    dotGitDirectory.set(layout.projectDirectory.dir('.git'))
                    output.set(layout.buildDirectory.file('extra/git.properties'))
                }
            """.trimIndent())

            runner("extraGit").build().task(":$TASK") shouldBe null
            properties("build/extra/git.properties")["git.commit.id.abbrev"] shouldBe commit.name.take(7)
        }
    }

    "a manually registered task reports Git failures unless continuation is requested" {
        withProject {
            configure("""
                tasks.register('extraGit', io.hndrs.gradle.plugin.git.properties.GenerateGitPropertiesTask) {
                    dotGitDirectory.set(layout.projectDirectory.dir('missing'))
                    output.set(layout.buildDirectory.file('extra/git.properties'))
                    continueOnError.set(providers.gradleProperty('skipFailures').isPresent())
                }
            """.trimIndent())

            runner("extraGit").buildAndFail().output shouldContain "Cannot read Git metadata"
            runner("extraGit", "-PskipFailures").build().output shouldContain "Skipping Git metadata."
        }
    }

    "fails on a repository without a commit" {
        withProject {
            repository().close()
            runner(TASK).buildAndFail().task(":$TASK")?.outcome shouldBe FAILED
        }
    }

    "the extension allows generation and metadata providers to skip a failed Git read" {
        withProject {
            configure("""
                gitProperties { continueOnError.set(true) }
                assert !gitProperties.metadata.commit.id.isPresent()
            """.trimIndent())
            repository().close()
            val result = runner(TASK).build()
            assertSoftly(result) {
                task(":$TASK")?.outcome shouldBe SUCCESS
                output shouldContain "Skipping Git metadata."
            }
            resolve(GENERATED).shouldNotExist()
        }
    }

    "a signed commit preserves leading whitespace in its full message" {
        withProject {
            repository().close()
            val key = resolve("signing-key").absolutePath
            command("ssh-keygen", "-q", "-t", "ed25519", "-N", "", "-f", key)
            git("-c", "gpg.format=ssh", "-c", "user.signingKey=$key", "commit", "-S", "--allow-empty",
                "--cleanup=verbatim", "-m", "  subject\n\nbody  ")
            runner(TASK).build()
            assertSoftly(properties()) {
                this["git.commit.signed"] shouldBe "true"
                this["git.commit.message.full"] shouldBe "  subject\n\nbody  "
            }
        }
    }
})
