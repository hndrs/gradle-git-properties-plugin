package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.gradle.testkit.runner.TaskOutcome.SUCCESS

class GitBranchFunctionalTest : StringSpec({
    "the command line overrides the detected branch" {
        withProject {
            repository().use { it.commitChange() }
            val ci = mapOf("CI" to "true", "GITHUB_HEAD_REF" to "feature")
            val result = runner(TASK, "--branch-name=custom", environment = ci).build()
            result.task(":$TASK")?.outcome shouldBe SUCCESS
            properties()["git.branch"] shouldBe "custom"
        }
    }

    "skips a blank GitHub head ref on a push" {
        withProject {
            repository().use { it.commitChange() }
            val ci = mapOf("CI" to "true", "GITHUB_HEAD_REF" to "", "GITHUB_REF_NAME" to "release")
            runner(TASK, environment = ci).build()
            properties()["git.branch"] shouldBe "release"
        }
    }

    "falls back to the local branch when the CI branch is whitespace" {
        withProject {
            repository().use { it.commitChange() }
            val ci = mapOf("GITLAB_CI" to "true", "CI_COMMIT_REF_NAME" to "  ")
            runner(TASK, environment = ci).build()
            properties()["git.branch"] shouldBe "main"
        }
    }

    "a blank override falls back to CI" {
        withProject {
            repository().use { it.commitChange() }
            val ci = mapOf("CI" to "true", "GITHUB_REF_NAME" to "release")
            runner(TASK, "--branch-name=  ", environment = ci).build()
            properties()["git.branch"] shouldBe "release"
        }
    }

    val branches = mapOf(
        "main" to emptyMap(),
        "actions" to mapOf("GITHUB_ACTIONS" to "true", "GITHUB_REF_NAME" to "actions"),
        "gitlab" to mapOf("GITLAB_CI" to "true", "CI_COMMIT_REF_NAME" to "gitlab"),
        "travis" to mapOf("TRAVIS" to "true", "TRAVIS_BRANCH" to "travis"),
        "pull-request" to mapOf("CI" to "true", "GITHUB_HEAD_REF" to "pull-request"),
        "push" to mapOf("CI" to "true", "GITHUB_REF_NAME" to "push")
    )
    for ((branch, environment) in branches) {
        "resolves the $branch branch" {
            withProject {
                repository().use { it.commitChange() }
                runner(TASK, environment = environment).build().task(":$TASK")?.outcome shouldBe SUCCESS
                properties()["git.branch"] shouldBe branch
            }
        }
    }
})
