package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

class ConfigurationCacheFunctionalTest : StringSpec({
    "CI branch changes refresh the file without reconfiguring the build" {
        withProject {
            repository().use { it.commitChange() }
            val ci = mapOf("CI" to "true", "GITHUB_REF_NAME" to "develop")
            runner(TASK, environment = ci, buildCache = false).build()
            properties()["git.branch"] shouldBe "develop"

            val pr = ci + ("GITHUB_HEAD_REF" to "feature")
            val changed = runner(TASK, environment = pr, buildCache = false).build()
            changed.output shouldContain "Configuration cache entry reused"
            changed.task(":$TASK")?.outcome shouldBe SUCCESS
            properties()["git.branch"] shouldBe "feature"

            val local = runner(TASK, buildCache = false).build()
            local.output shouldContain "Configuration cache entry reused"
            properties()["git.branch"] shouldBe "main"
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

    "an absent branch override falls back to the current CI branch" {
        withProject {
            configure("tasks.named('$TASK') { branchName.set(providers.environmentVariable('BRANCH_OVERRIDE')) }")
            repository().use { it.commitChange() }
            val ci = mapOf("TRAVIS" to "true", "TRAVIS_BRANCH" to "one")
            runner(TASK, environment = ci, buildCache = false).build()
            properties()["git.branch"] shouldBe "one"

            val changed = runner(TASK, environment = ci + ("TRAVIS_BRANCH" to "two"), buildCache = false).build()
            changed.output shouldContain "Configuration cache entry reused"
            properties()["git.branch"] shouldBe "two"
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
                val output = "out/resources/main/git.properties"
                app.properties(output)["git.commit.id"] shouldBe first.name

                val next = git.commitChange()
                val changed = runner(":app:$TASK", buildCache = false).build()
                changed.output shouldContain "Configuration cache entry reused"
                app.properties(output)["git.commit.id"] shouldBe next.name
            }
        }
    }
})
