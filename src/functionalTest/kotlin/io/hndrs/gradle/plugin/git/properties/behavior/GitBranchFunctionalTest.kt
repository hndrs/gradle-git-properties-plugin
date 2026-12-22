package io.hndrs.gradle.plugin.git.properties.behavior

import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.git
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.properties
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.core.spec.style.StringSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import org.gradle.testkit.runner.TaskOutcome.SUCCESS

class GitBranchFunctionalTest : StringSpec({
    "the command line overrides the branch configured on the extension" {
        withProject {
            configure("gitProperties { branchName.set('release') }")
            initialCommit()

            runner(TASK, "--branch-name=hotfix").build()

            properties()["git.branch"] shouldBe "hotfix"
        }
    }

    "the command line overrides the detected branch" {
        withProject {
            initialCommit()
            val ci = mapOf("CI" to "true", "GITHUB_HEAD_REF" to "feature")
            val result = runner(TASK, "--branch-name=custom", environment = ci).build()
            result.task(":$TASK")?.outcome shouldBe SUCCESS
            properties()["git.branch"] shouldBe "custom"
        }
    }

    "skips a blank GitHub head ref on a push" {
        withProject {
            initialCommit()
            val ci = mapOf("CI" to "true", "GITHUB_HEAD_REF" to "", "GITHUB_REF_NAME" to "release")
            runner(TASK, environment = ci).build()
            properties()["git.branch"] shouldBe "release"
        }
    }

    "falls back to the local branch when the CI branch is whitespace" {
        withProject {
            initialCommit()
            val ci = mapOf("GITLAB_CI" to "true", "CI_COMMIT_REF_NAME" to "  ")
            runner(TASK, environment = ci).build()
            properties()["git.branch"] shouldBe "main"
        }
    }

    "a blank override falls back to CI" {
        withProject {
            initialCommit()
            val ci = mapOf("CI" to "true", "GITHUB_REF_NAME" to "release")
            runner(TASK, "--branch-name=  ", environment = ci).build()
            properties()["git.branch"] shouldBe "release"
        }
    }

    "uses the checked out branch outside CI" {
        withProject {
            initialCommit()
            runner(TASK).build()
            properties()["git.branch"] shouldBe "main"
        }
    }

    "uses the commit ID on a detached HEAD when CI supplies no ref" {
        withProject {
            val commit = initialCommit()
            git("checkout", "--detach")
            runner(TASK, environment = mapOf("CI" to "true")).build()
            properties()["git.branch"] shouldBe commit.name
        }
    }

    val branches = mapOf(
        "feature/github" to mapOf(
            "GITHUB_ACTIONS" to "true", "GITHUB_HEAD_REF" to "feature/github", "GITHUB_REF_NAME" to "42/merge"
        ),
        "feature/gitlab" to mapOf(
            "GITLAB_CI" to "true", "CI_MERGE_REQUEST_SOURCE_BRANCH_NAME" to "feature/gitlab",
            "CI_COMMIT_REF_NAME" to "refs/merge-requests/42/merge"
        ),
        "feature/travis" to mapOf(
            "TRAVIS" to "true", "TRAVIS_PULL_REQUEST_BRANCH" to "feature/travis", "TRAVIS_BRANCH" to "main"
        ),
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

    withData(nameFn = { "resolves ${it.key} on a detached HEAD" }, branches.entries) { (branch, environment) ->
        withProject {
            initialCommit()
            git("checkout", "--detach")
            runner(TASK, environment = environment).build().task(":$TASK")?.outcome shouldBe SUCCESS
            properties()["git.branch"] shouldBe branch
        }
    }
})
