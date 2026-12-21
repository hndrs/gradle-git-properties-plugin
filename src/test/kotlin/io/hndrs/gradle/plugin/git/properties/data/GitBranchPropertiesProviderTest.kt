package io.hndrs.gradle.plugin.git.properties.data

import io.hndrs.gradle.plugin.git.properties.data.GitBranchPropertiesProvider.EnvProvider
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.eclipse.jgit.api.Git

class GitBranchPropertiesProviderTest : StringSpec({

    beforeTest {
        mockkObject(EnvProvider)
        every { EnvProvider.getEnv(any()) } returns null
    }

    afterTest { unmockkObject(EnvProvider) }

    val git = mockk<Git> {
        every { repository.branch } returns "git-main"
    }

    "resolves git branch via branch-name-option" {
        val underTest = GitBranchPropertiesProvider(git, "main")
        underTest.get() shouldBe mapOf(
            "git.branch" to "main"
        )
    }

    "resolves git branch via git" {
        val underTest = GitBranchPropertiesProvider(git, null)
        underTest.get() shouldBe mapOf(
            "git.branch" to "git-main"
        )
    }

    "ignores a disabled CI environment" {
        every { EnvProvider.getEnv("CI") } returns "false"
        every { EnvProvider.getEnv("GITHUB_REF_NAME") } returns "stale"
        GitBranchPropertiesProvider(git, null).get()["git.branch"] shouldBe "git-main"
    }

    "resolves git branch for github actions via env GITHUB_HEAD_REF" {
        val underTest = GitBranchPropertiesProvider(git, null)

        every { EnvProvider.getEnv("CI") } returns "true"
        every { EnvProvider.getEnv("GITHUB_HEAD_REF") } returns "head-ref-main"

        underTest.get() shouldBe mapOf(
            "git.branch" to "head-ref-main"
        )
    }

    "resolves git branch for github actions via env GITHUB_REF_NAME" {
        val underTest = GitBranchPropertiesProvider(git, null)

        every { EnvProvider.getEnv("CI") } returns "true"
        every { EnvProvider.getEnv("GITHUB_REF_NAME") } returns "ref-main"

        underTest.get() shouldBe mapOf(
            "git.branch" to "ref-main"
        )
    }

    "resolves git branch for gitlab-ci via env CI_COMMIT_REF_NAME" {
        val underTest = GitBranchPropertiesProvider(git, null)
        every { EnvProvider.getEnv("GITLAB_CI") } returns "true"
        every { EnvProvider.getEnv("CI_COMMIT_REF_NAME") } returns "gitlab-main"

        underTest.get() shouldBe mapOf(
            "git.branch" to "gitlab-main"
        )
    }

    "resolves git branch for travis-ci via env TRAVIS_BRANCH" {
        val underTest = GitBranchPropertiesProvider(git, null)
        every { EnvProvider.getEnv("TRAVIS") } returns "true"
        every { EnvProvider.getEnv("TRAVIS_BRANCH") } returns "travis-main"

        underTest.get() shouldBe mapOf(
            "git.branch" to "travis-main"
        )
    }

    fun resolve(vararg environment: Pair<String, String>): Any? {
        environment.forEach { (name, value) -> every { EnvProvider.getEnv(name) } returns value }
        return GitBranchPropertiesProvider(git, null).get()["git.branch"]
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
        resolve("TEAMCITY_VERSION" to "2026.1", "TEAMCITY_BUILD_BRANCH" to "<default>") shouldBe "git-main"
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
        ) shouldBe "git-main"
    }

    "CodeBuild accepts an explicit source ref without a webhook" {
        resolve("CODEBUILD_BUILD_ARN" to "build", "CODEBUILD_SOURCE_VERSION" to "refs/heads/fix/login") shouldBe "fix/login"
    }

    "a branch override is used verbatim even on Azure" {
        every { EnvProvider.getEnv("TF_BUILD") } returns "True"
        every { EnvProvider.getEnv("BUILD_SOURCEBRANCH") } returns "refs/heads/ci"
        GitBranchPropertiesProvider(git, "refs/heads/manual").get()["git.branch"] shouldBe "refs/heads/manual"
    }

    "tag builds fall back to the provider's tag name" {
        resolve("CIRCLECI" to "true", "CIRCLE_BRANCH" to "", "CIRCLE_TAG" to "v1") shouldBe "v1"
    }

    "Bitbucket uses the tag when no branch is present" {
        resolve("BITBUCKET_BUILD_NUMBER" to "12", "BITBUCKET_TAG" to "v2") shouldBe "v2"
    }

    "branch variables alone do not enable a CI provider" {
        resolve("BRANCH_NAME" to "stale", "GIT_BRANCH" to "stale", "CIRCLE_BRANCH" to "stale") shouldBe "git-main"
    }

    "a disabled CI provider is ignored" {
        resolve("CIRCLECI" to "False", "CIRCLE_BRANCH" to "stale") shouldBe "git-main"
    }

    "explicit CI detection takes precedence over the generic CI fallback" {
        resolve(
            "CI" to "true", "GITHUB_REF_NAME" to "stale", "CIRCLECI" to "true", "CIRCLE_BRANCH" to "branch/topic"
        ) shouldBe "branch/topic"
    }
})
