package io.hndrs.gradle.plugin.git.properties.data

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class CiBranchResolverTest : StringSpec({
    val ciVariables = mapOf(
        "GITLAB_CI" to "true", "CI_COMMIT_REF_NAME" to "gitlab",
        "GITHUB_ACTIONS" to "true", "GITHUB_REF_NAME" to "github"
    )

    val environment = Environment(ciVariables::get)

    "the first enabled strategy with a branch wins in the supplied order" {
        CiBranchResolver(environment).resolve() shouldBe
            ResolvedBranch("gitlab", "GitLab CI (CI_COMMIT_REF_NAME)")
        CiBranchResolver(environment, listOf(GitHubActions, GitLab)).resolve() shouldBe
            ResolvedBranch("github", "GitHub Actions (GITHUB_REF_NAME)")
    }

    "an empty strategy list disables detection" {
        CiBranchResolver(environment, emptyList()).resolve() shouldBe null
    }

    "a reused resolver reads the current environment and skips missing branches" {
        val current = ciVariables.toMutableMap()
        val resolver = CiBranchResolver(Environment(current::get))

        assertSoftly(resolver) {
            resolve() shouldBe ResolvedBranch("gitlab", "GitLab CI (CI_COMMIT_REF_NAME)")
            current["CI_COMMIT_REF_NAME"] = " "
            resolve() shouldBe ResolvedBranch("github", "GitHub Actions (GITHUB_REF_NAME)")
        }
    }

    fun resolve(vararg variables: Pair<String, String>): String? =
        CiBranchResolver(Environment(mapOf(*variables)::get)).resolve()?.name

    "generic CI uses the GitHub pull request head ref" {
        resolve("CI" to "true", "GITHUB_HEAD_REF" to "head-ref-main") shouldBe "head-ref-main"
    }

    "generic CI uses the GitHub ref name on a push" {
        resolve("CI" to "true", "GITHUB_REF_NAME" to "ref-main") shouldBe "ref-main"
    }

    "GitLab uses the commit ref name" {
        resolve("GITLAB_CI" to "true", "CI_COMMIT_REF_NAME" to "gitlab-main") shouldBe "gitlab-main"
    }

    "Travis uses the build branch" {
        resolve("TRAVIS" to "true", "TRAVIS_BRANCH" to "travis-main") shouldBe "travis-main"
    }

    "GitLab and Travis keep the tag when the source branch is blank" {
        assertSoftly {
            resolve(
                "GITLAB_CI" to "true", "CI_MERGE_REQUEST_SOURCE_BRANCH_NAME" to " ", "CI_COMMIT_REF_NAME" to "v1"
            ) shouldBe "v1"
            resolve(
                "TRAVIS" to "true", "TRAVIS_PULL_REQUEST_BRANCH" to "", "TRAVIS_BRANCH" to "v1"
            ) shouldBe "v1"
        }
    }

    "Jenkins prefers the pull request source to the checkout and job names" {
        resolve(
            "JENKINS_URL" to "https://jenkins.example.org", "CHANGE_BRANCH" to "feature/login",
            "BRANCH_NAME" to "PR-12", "GIT_LOCAL_BRANCH" to "merge", "GIT_BRANCH" to "origin/PR-12"
        ) shouldBe "feature/login"
    }

    "Jenkins falls back to the remote branch without losing nested path components" {
        resolve("JOB_NAME" to "build", "GIT_LOCAL_BRANCH" to " ", "GIT_BRANCH" to "origin/fix/login") shouldBe "fix/login"
    }

    "Bamboo prefers the pull request source branch" {
        resolve(
            "bamboo_buildKey" to "APP-TEST", "bamboo_repository_pr_sourceBranch" to "fix/login",
            "bamboo_planRepository_branch" to "main"
        ) shouldBe "fix/login"
    }

    "TeamCity ignores its default branch placeholder" {
        resolve("TEAMCITY_VERSION" to "2026.1", "TEAMCITY_BUILD_BRANCH" to "<default>") shouldBe null
    }

    "Azure preserves a pull request merge ref when the source is unknown" {
        resolve("TF_BUILD" to "True", "BUILD_SOURCEBRANCH" to "refs/pull/42/merge") shouldBe "refs/pull/42/merge"
    }

    "Azure strips only the outer tag prefix" {
        resolve("TF_BUILD" to "True", "BUILD_SOURCEBRANCH" to "refs/tags/release/v1") shouldBe "release/v1"
    }

    "CodeBuild prefers the head ref to the pull request number" {
        resolve(
            "CODEBUILD_BUILD_ARN" to "build", "CODEBUILD_WEBHOOK_HEAD_REF" to "refs/heads/feature/one",
            "CODEBUILD_WEBHOOK_TRIGGER" to "pr/12"
        ) shouldBe "feature/one"
    }

    "CodeBuild accepts a branch trigger without stripping a real branch prefix" {
        resolve("CODEBUILD_BUILD_ARN" to "build", "CODEBUILD_WEBHOOK_TRIGGER" to "branch/branch/one") shouldBe "branch/one"
    }

    "CodeBuild ignores a pull request number and an ambiguous source version" {
        resolve(
            "CODEBUILD_BUILD_ARN" to "build", "CODEBUILD_WEBHOOK_TRIGGER" to "pr/12",
            "CODEBUILD_SOURCE_VERSION" to "0123456789abcdef"
        ) shouldBe null
    }

    "CodeBuild accepts an explicit source ref without a webhook" {
        resolve("CODEBUILD_BUILD_ARN" to "build", "CODEBUILD_SOURCE_VERSION" to "refs/heads/fix/login") shouldBe "fix/login"
    }

    "CircleCI falls back to the tag when the branch is empty" {
        resolve("CIRCLECI" to "true", "CIRCLE_BRANCH" to "", "CIRCLE_TAG" to "v1") shouldBe "v1"
    }

    "Bitbucket uses the tag when no branch is present" {
        resolve("BITBUCKET_BUILD_NUMBER" to "12", "BITBUCKET_TAG" to "v2") shouldBe "v2"
    }

    "branch variables alone do not enable a CI provider" {
        resolve("BRANCH_NAME" to "stale", "GIT_BRANCH" to "stale", "CIRCLE_BRANCH" to "stale") shouldBe null
    }

    "a disabled CI provider is ignored" {
        resolve("CIRCLECI" to "False", "CIRCLE_BRANCH" to "stale") shouldBe null
    }

    "explicit CI detection takes precedence over the generic CI fallback" {
        resolve(
            "CI" to "true", "GITHUB_REF_NAME" to "stale", "CIRCLECI" to "true", "CIRCLE_BRANCH" to "branch/topic"
        ) shouldBe "branch/topic"
    }
})
