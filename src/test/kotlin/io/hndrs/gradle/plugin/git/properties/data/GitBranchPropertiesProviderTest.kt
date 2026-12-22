package io.hndrs.gradle.plugin.git.properties.data

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.eclipse.jgit.api.Git

class GitBranchPropertiesProviderTest : StringSpec({

    val git = mockk<Git> {
        every { repository.fullBranch } returns "refs/heads/git-main"
    }

    "uses the explicit branch when the checkout has a different name" {
        val resolver = CiBranchResolver(Environment { error("An override must skip CI detection") })
        GitBranchPropertiesProvider(git, "main", resolver).get() shouldBe mapOf("git.branch" to "main")
    }

    "falls back to the local branch outside CI" {
        val resolver = CiBranchResolver(Environment { null })
        GitBranchPropertiesProvider(git, null, resolver).get() shouldBe mapOf("git.branch" to "git-main")
    }

    "ignores a disabled CI environment" {
        val env = mapOf("CI" to "false", "GITHUB_REF_NAME" to "stale")
        val resolver = CiBranchResolver(Environment(env::get))
        GitBranchPropertiesProvider(git, null, resolver).get()["git.branch"] shouldBe "git-main"
    }

    "uses the detected CI branch before the local branch" {
        val env = mapOf("GITHUB_ACTIONS" to "true", "GITHUB_HEAD_REF" to "feature")
        val resolver = CiBranchResolver(Environment(env::get))
        GitBranchPropertiesProvider(git, null, resolver).get() shouldBe mapOf("git.branch" to "feature")
    }

    "a branch override is used verbatim even on Azure" {
        val env = mapOf("TF_BUILD" to "True", "BUILD_SOURCEBRANCH" to "refs/heads/ci")
        val resolver = CiBranchResolver(Environment(env::get))
        GitBranchPropertiesProvider(git, "refs/heads/manual", resolver).get()["git.branch"] shouldBe "refs/heads/manual"
    }
})
