package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.FAILED
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS

class GitPropertiesFunctionalTest : StringSpec({
    "generates properties from the current commit" {
        withProject {
            val commit = repository().use { it.commitChange() }
            runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
            properties()["git.commit.id"] shouldBe commit.name
        }
    }

    "classes generates the main resource when Java is applied" {
        withProject {
            configure("apply plugin: 'java'")
            repository().use { it.commitChange() }
            runner("classes").build().task(":$TASK")?.outcome shouldBe SUCCESS
            resolve(GENERATED).exists() shouldBe true
        }
    }

    "an empty repository fails generation unless explicitly allowed" {
        withProject {
            repository().close()
            runner(TASK).buildAndFail().task(":$TASK")?.outcome shouldBe FAILED
            runner(TASK, "--continue-on-error").build().output shouldContain "continuing build with --continue-on-error"
        }
    }

    "the command line overrides the detected branch" {
        withProject {
            repository().use { it.commitChange() }
            runner(TASK, "--branch-name=custom").build()
            properties()["git.branch"] shouldBe "custom"
        }
    }

    val branches = mapOf(
        "main" to emptyMap(),
        "gitlab" to mapOf("GITLAB_CI" to "true", "CI_COMMIT_REF_NAME" to "gitlab"),
        "travis" to mapOf("TRAVIS" to "true", "TRAVIS_BRANCH" to "travis"),
        "pull-request" to mapOf("CI" to "true", "GITHUB_HEAD_REF" to "pull-request"),
        "push" to mapOf("CI" to "true", "GITHUB_REF_NAME" to "push")
    )
    for ((branch, environment) in branches) {
        "resolves the $branch branch" {
            withProject {
                repository().use { it.commitChange() }
                runner(TASK, environment = environment).build()
                properties()["git.branch"] shouldBe branch
            }
        }
    }

    "restores cached output and invalidates on a new commit or Git config change" {
        withProject {
            repository().use { git ->
                val first = git.commitChange()
                runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
                resolve("build").deleteRecursively()
                runner(TASK).build().task(":$TASK")?.outcome shouldBe FROM_CACHE
                properties()["git.commit.id"] shouldBe first.name

                val next = git.commitChange()
                runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
                properties()["git.commit.id"] shouldBe next.name

                git.repository.config.apply {
                    setString("user", null, "name", "Builder")
                    save()
                }
                runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
                properties()["git.build.user.name"] shouldBe "Builder"
            }
        }
    }
})
