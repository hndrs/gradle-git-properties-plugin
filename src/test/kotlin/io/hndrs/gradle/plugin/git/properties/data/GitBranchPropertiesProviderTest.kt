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

    "uses the explicit branch when the checkout has a different name" {
        GitBranchPropertiesProvider(git, "main").get() shouldBe mapOf("git.branch" to "main")
    }

    "falls back to the local branch outside CI" {
        GitBranchPropertiesProvider(git, null).get() shouldBe mapOf("git.branch" to "git-main")
    }

    "ignores a disabled CI environment" {
        every { EnvProvider.getEnv("CI") } returns "false"
        every { EnvProvider.getEnv("GITHUB_REF_NAME") } returns "stale"

        GitBranchPropertiesProvider(git, null).get()["git.branch"] shouldBe "git-main"
    }

    "uses the detected CI branch before the local branch" {
        every { EnvProvider.getEnv("GITHUB_ACTIONS") } returns "true"
        every { EnvProvider.getEnv("GITHUB_HEAD_REF") } returns "feature"

        GitBranchPropertiesProvider(git, null).get() shouldBe mapOf("git.branch" to "feature")
    }

    "a branch override is used verbatim even on Azure" {
        every { EnvProvider.getEnv("TF_BUILD") } returns "True"
        every { EnvProvider.getEnv("BUILD_SOURCEBRANCH") } returns "refs/heads/ci"
        GitBranchPropertiesProvider(git, "refs/heads/manual").get()["git.branch"] shouldBe "refs/heads/manual"
    }
})
