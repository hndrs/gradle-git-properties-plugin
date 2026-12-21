package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import java.io.File
import java.util.zip.ZipFile

class RepositoryFunctionalTest : StringSpec({
    "a missing checkout fails by default and recovers after a skipped generation" {
        withProject {
            runner(TASK).buildAndFail().output shouldContain "Cannot read Git metadata"
            runner(TASK, "--continue-on-error").build()
            resolve(GENERATED).exists() shouldBe false

            val commit = repository().use { it.commitChange() }
            val recovered = runner(TASK, "--continue-on-error").build()
            recovered.output shouldContain "Configuration cache entry reused"
            properties()["git.commit.id"] shouldBe commit.name
        }
    }

    "continuing after a failed read removes stale metadata from the file, cache and jar" {
        withProject {
            configure("""
                apply plugin: 'java'
                generateGitProperties.continueOnError.set(true)
            """.trimIndent())
            repository().use { it.commitChange() }
            runner("jar").build()
            val jar = resolve("build/libs/app.jar")
            ZipFile(jar).use { it.getEntry("git.properties") != null } shouldBe true

            git("checkout", "--orphan", "empty")
            runner("jar").build()
            resolve(GENERATED).exists() shouldBe false
            ZipFile(jar).use { it.getEntry("git.properties") } shouldBe null

            runner("clean", "jar").build()
            ZipFile(jar).use { it.getEntry("git.properties") } shouldBe null
        }
    }

    "an external Git config change invalidates cached metadata" {
        withProject {
            val config = resolve("builder.cfg")
            config.writeText("[user]\n name = Original\n")
            repository().use { git ->
                git.commitChange()
                git.repository.config.apply {
                    setString("include", null, "path", config.absolutePath)
                    save()
                }
            }
            runner(TASK).build()
            properties()["git.build.user.name"] shouldBe "Original"
            config.writeText("[user]\n name = Replacement\n")
            resolve("build").deleteRecursively()
            val result = runner(TASK).build()
            result.output shouldContain "Configuration cache entry reused"
            result.task(":$TASK")?.outcome shouldBe SUCCESS
            properties()["git.build.user.name"] shouldBe "Replacement"

            resolve(".git/irrelevant").writeText("noise")
            resolve("build").deleteRecursively()
            runner(TASK).build().task(":$TASK")?.outcome shouldBe FROM_CACHE
        }
    }

    "a linked worktree reports its own branch and commit" {
        withProject {
            val other = resolve("other")
            repository().use { it.commitChange() }
            git("worktree", "add", "-b", "feature", other.absolutePath)
            other.git("commit", "--allow-empty", "-m", "worktree")
            configure("generateGitProperties.dotGitDirectory.set(layout.projectDirectory.dir('other/.git'))")
            runner(TASK).build()
            properties()["git.branch"] shouldBe "feature"
            properties()["git.commit.id"] shouldBe other.git("rev-parse", "HEAD")
        }
    }

    "a submodule resolves the git directory relative to its pointer file" {
        withProject {
            val source = resolve("source")
            val commit = source.repository().use { it.commitChange() }
            repository().use { it.commitChange() }
            git("-c", "protocol.file.allow=always", "submodule", "add", source.absolutePath, "module")
            configure("generateGitProperties.dotGitDirectory.set(layout.projectDirectory.dir('module/.git'))")
            runner(TASK).build()
            properties()["git.commit.id"] shouldBe commit.name
        }
    }

    "a detached tag in a shallow clone is read without history" {
        withProject {
            val source = resolve("source")
            val commit = source.repository().use {
                it.commitChange()
                it.commitChange()
            }
            source.git("tag", "v1")
            git("clone", "--depth=1", "--branch=v1", source.toPath().toUri().toString(), "shallow")
            configure("generateGitProperties.dotGitDirectory.set(layout.projectDirectory.dir('shallow/.git'))")
            runner(TASK).build()
            properties()["git.commit.id"] shouldBe commit.name
            properties()["git.branch"] shouldBe commit.name
            properties()["git.commit.signed"] shouldBe "false"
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
            properties()["git.commit.signed"] shouldBe "true"
            properties()["git.commit.message.full"] shouldBe "  subject\n\nbody  "
        }
    }
})

private fun File.git(vararg args: String) = command(
    "git", "-c", "user.name=Tester", "-c", "user.email=test@example.org", "-c", "commit.gpgSign=false", *args
)

private fun File.command(vararg args: String): String {
    val process = ProcessBuilder(*args).directory(this).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    check(process.waitFor() == 0) { output }
    return output.trim()
}
