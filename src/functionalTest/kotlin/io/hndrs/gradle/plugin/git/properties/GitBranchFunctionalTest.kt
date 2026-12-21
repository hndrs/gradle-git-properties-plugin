package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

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

    "CI branch changes on a detached HEAD reuse the configuration and the correct cached output" {
        withProject {
            repository().use { it.commitChange() }
            git("checkout", "--detach")
            val azure = mapOf(
                "TF_BUILD" to "True", "BUILD_SOURCEBRANCH" to "refs/pull/42/merge",
                "SYSTEM_PULLREQUEST_SOURCEBRANCH" to "refs/heads/fix/login"
            )
            runner(TASK, environment = azure).build()
            properties()["git.branch"] shouldBe "fix/login"

            val jenkins = mapOf("JOB_NAME" to "app", "BRANCH_NAME" to "fix/login")
            val same = runner(TASK, environment = jenkins).build()
            same.output shouldContain "Configuration cache entry reused"
            same.task(":$TASK")?.outcome shouldBe UP_TO_DATE

            val changed = runner(TASK, environment = jenkins + ("BRANCH_NAME" to "main")).build()
            changed.output shouldContain "Configuration cache entry reused"
            changed.task(":$TASK")?.outcome shouldBe SUCCESS
            properties()["git.branch"] shouldBe "main"

            val restored = runner(TASK, environment = azure).build()
            restored.output shouldContain "Configuration cache entry reused"
            restored.task(":$TASK")?.outcome shouldBe FROM_CACHE
            properties()["git.branch"] shouldBe "fix/login"
        }
    }

    val branches = mapOf(
        "main" to emptyMap(),
        "actions" to mapOf("GITHUB_ACTIONS" to "true", "GITHUB_REF_NAME" to "actions"),
        "gitlab" to mapOf("GITLAB_CI" to "true", "CI_COMMIT_REF_NAME" to "gitlab"),
        "travis" to mapOf("TRAVIS" to "true", "TRAVIS_BRANCH" to "travis"),
        "pull-request" to mapOf("CI" to "true", "GITHUB_HEAD_REF" to "pull-request"),
        "push" to mapOf("CI" to "true", "GITHUB_REF_NAME" to "push"),
        "jenkins" to mapOf("JOB_NAME" to "app", "GIT_LOCAL_BRANCH" to "jenkins"),
        "teamcity" to mapOf("TEAMCITY_VERSION" to "2026.1", "TEAMCITY_BUILD_BRANCH" to "teamcity"),
        "bamboo" to mapOf("bamboo_buildKey" to "APP-TEST", "bamboo_planRepository_branch" to "bamboo"),
        "circle" to mapOf("CIRCLECI" to "true", "CIRCLE_BRANCH" to "circle"),
        "azure" to mapOf("TF_BUILD" to "True", "BUILD_SOURCEBRANCH" to "refs/heads/azure"),
        "bitbucket" to mapOf("BITBUCKET_BUILD_NUMBER" to "123", "BITBUCKET_BRANCH" to "bitbucket"),
        "codebuild" to mapOf("CODEBUILD_BUILD_ARN" to "build", "CODEBUILD_WEBHOOK_HEAD_REF" to "refs/heads/codebuild")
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
