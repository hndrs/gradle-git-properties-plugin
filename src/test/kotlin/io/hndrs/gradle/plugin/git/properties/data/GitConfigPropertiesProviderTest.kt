package io.hndrs.gradle.plugin.git.properties.data

import io.kotest.core.spec.style.StringSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.StoredConfig

class GitConfigPropertiesProviderTest : StringSpec({
    "reads the build user and removes credentials from the remote URL" {
        val git = gitWithOrigin("https://name:password@github.com/hndrs/repo.git") {
            every { getString("user", null, "email") } returns "john.smith@gradlemail.com"
            every { getString("user", null, "name") } returns "John Smith"
        }

        GitConfigPropertiesProvider(git, GitConfigPropertiesProvider.supportedKeys).get() shouldBe mapOf(
            "git.build.user.email" to "john.smith@gradlemail.com",
            "git.build.user.name" to "John Smith",
            "git.remote.origin.url" to "https://github.com/hndrs/repo.git"
        )
    }

    "selecting only the remote skips the build user lookup" {
        val url = "https://example.org/repo.git"
        val provider = GitConfigPropertiesProvider(gitWithOrigin(url), setOf("git.remote.origin.url"))

        provider.get() shouldBe mapOf("git.remote.origin.url" to url)
    }

    "removes encoded credentials and URL parameters without changing the path" {
        origin("https://name:p%40ss@host.example:8443/name/@repo%20one.git?token=secret#fragment") shouldBe
            "https://host.example:8443/name/@repo%20one.git"
    }

    "removes the username from an HTTPS remote" {
        origin("https://team@host.example/team/project.git") shouldBe "https://host.example/team/project.git"
    }

    "removes query parameters even without a username" {
        origin("https://host.example/repo.git?token=secret") shouldBe "https://host.example/repo.git"
    }

    withData(
        nameFn = { url -> "preserves the remote $url" },
        "git@github.com:hndrs/repo.git",
        "github.com:hndrs/repo.git",
        "git@github.com/hndrs/gradle-git-properties-plugin.git",
        "ssh://git@host.example:2222/team/repo.git",
        "someUnrelatedString"
    ) { url ->
        origin(url) shouldBe url
    }

    "strips SSH passwords and retains the port and path" {
        origin("ssh://git:p%40ss@host.example:2222/team/repo.git") shouldBe "ssh://host.example:2222/team/repo.git"
    }

    withData(mapOf(
        "omits a remote with ambiguous credentials" to "https://user:pass@bad@host.example/repo.git",
        "omits a remote with invalid URI syntax" to "https>"
    )) { url ->
        origin(url) shouldBe null
    }
})

private fun origin(url: String): Any? =
    GitConfigPropertiesProvider(gitWithOrigin(url), setOf("git.remote.origin.url")).get()["git.remote.origin.url"]

private fun gitWithOrigin(url: String, configure: StoredConfig.() -> Unit = {}): Git {
    val config = mockk<StoredConfig> {
        every { load() } returns Unit
        every { getString("remote", "origin", "url") } returns url
    }.apply(configure)
    return mockk { every { repository.config } returns config }
}
