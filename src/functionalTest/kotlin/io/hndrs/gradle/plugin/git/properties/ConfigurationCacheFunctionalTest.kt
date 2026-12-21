package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE
import java.io.File

class ConfigurationCacheFunctionalTest : StringSpec({
    "CI branch changes refresh the file without reconfiguring the build" {
        withProject {
            repository().use { it.commitChange() }
            val ci = mapOf("CI" to "true", "GITHUB_REF_NAME" to "develop")
            runner(TASK, buildCache = false).build()
            properties()["git.branch"] shouldBe "main"

            assertBranchOnReuse("develop", ci)
            assertBranchOnReuse("feature", ci + ("GITHUB_HEAD_REF" to "feature"))
            assertBranchOnReuse("main", emptyMap())
        }
    }

    "a branch override stays up to date when the CI branch changes" {
        withProject {
            repository().use { it.commitChange() }
            val ci = mapOf("GITLAB_CI" to "true", "CI_COMMIT_REF_NAME" to "feature")
            runner(TASK, "--branch-name=release", environment = ci, buildCache = false).build()
            val local = runner(TASK, "--branch-name=release", buildCache = false).build()
            local.output shouldContain "Configuration cache entry reused"
            local.task(":$TASK")?.outcome shouldBe UP_TO_DATE
            properties()["git.branch"] shouldBe "release"
        }
    }

    "removing a provider override restores CI branch tracking" {
        withProject {
            configure("tasks.named('$TASK') { branchName.set(providers.environmentVariable('BRANCH_OVERRIDE')) }")
            repository().use { it.commitChange() }
            val ci = mapOf("TRAVIS" to "true", "TRAVIS_BRANCH" to "one")
            runner(TASK, environment = ci, buildCache = false).build()
            properties()["git.branch"] shouldBe "one"

            assertBranchOnReuse("release", ci + ("BRANCH_OVERRIDE" to "release"))
            assertBranchOnReuse("one", ci)
            assertBranchOnReuse("two", ci + ("TRAVIS_BRANCH" to "two"))
        }
    }

    "custom paths survive a local branch switch at the same commit" {
        withProject {
            configure("""
                tasks.named('$TASK') {
                    dotGitDirectory.set(layout.projectDirectory.dir('checkout/.git'))
                    output.set(layout.buildDirectory.file('custom/git.properties'))
                }
            """.trimIndent())
            val output = "build/custom/git.properties"
            resolve("checkout").repository().use { git ->
                val commit = git.commitChange()
                runner(TASK, buildCache = false).build()
                properties(output)["git.branch"] shouldBe "main"

                git.checkout().setCreateBranch(true).setName("feature").call()
                val changed = runner(TASK, buildCache = false).build()
                changed.output shouldContain "Configuration cache entry reused"
                changed.task(":$TASK")?.outcome shouldBe SUCCESS
                properties(output)["git.commit.id"] shouldBe commit.name
                properties(output)["git.branch"] shouldBe "feature"
                resolve(GENERATED).exists() shouldBe false
            }
        }
    }

    "subprojects use the root checkout and their own build directory on reuse" {
        withProject {
            resolve("settings.gradle").appendText("\ninclude 'app'\n")
            resolve("build.gradle").writeText("")
            val app = resolve("app").apply { mkdirs() }
            app.configure("layout.buildDirectory.set(layout.projectDirectory.dir('out'))")
            repository().use { git ->
                val first = git.commitChange()
                runner(":app:$TASK", buildCache = false).build()
                val output = "out/generated/resources/git/git.properties"
                app.properties(output)["git.commit.id"] shouldBe first.name

                val next = git.commitChange()
                val changed = runner(":app:$TASK", buildCache = false).build()
                changed.output shouldContain "Configuration cache entry reused"
                app.properties(output)["git.commit.id"] shouldBe next.name
            }
        }
    }
})

private fun File.assertBranchOnReuse(expected: String, environment: Map<String, String>) {
    val result = runner(TASK, environment = environment, buildCache = false).build()
    result.output shouldContain "Configuration cache entry reused"
    result.task(":$TASK")?.outcome shouldBe SUCCESS
    properties()["git.branch"] shouldBe expected
}
