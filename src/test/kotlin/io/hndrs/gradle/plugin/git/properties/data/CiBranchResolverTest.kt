package io.hndrs.gradle.plugin.git.properties.data

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class CiBranchResolverTest : StringSpec({
    val environment = mapOf(
        "GITLAB_CI" to "true", "CI_COMMIT_REF_NAME" to "gitlab",
        "GITHUB_ACTIONS" to "true", "GITHUB_REF_NAME" to "github"
    )

    "the first enabled strategy with a branch wins in the supplied order" {
        CiBranchResolver().resolve(environment::get) shouldBe "gitlab"
        CiBranchResolver(listOf(GitHubActions, GitLab)).resolve(environment::get) shouldBe "github"
    }

    "an empty strategy list disables detection" {
        CiBranchResolver(emptyList()).resolve(environment::get) shouldBe null
    }

    "a reused resolver reads the current environment and skips missing branches" {
        val resolver = CiBranchResolver(listOf(GitLab, GitHubActions))
        resolver.resolve(environment::get) shouldBe "gitlab"
        val changed = environment + ("CI_COMMIT_REF_NAME" to " ")
        resolver.resolve(changed::get) shouldBe "github"
    }
})
