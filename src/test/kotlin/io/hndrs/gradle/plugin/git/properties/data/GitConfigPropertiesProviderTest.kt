package io.hndrs.gradle.plugin.git.properties.data

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.StoredConfig

class GitConfigPropertiesProviderTest : StringSpec({

    val storedConfig = mockk<StoredConfig>() {
        every { load() } returns Unit
    }
    val git = mockk<Git>() {
        every { repository.config } returns storedConfig
    }

    val underTest = GitConfigPropertiesProvider(git)

    "selecting only the remote skips the build user lookup" {
        val url = "https://example.org/repo.git"
        val config = mockk<StoredConfig> {
            every { load() } returns Unit
            every { getString("remote", "origin", "url") } returns url
        }
        val repository = mockk<Git> { every { repository.config } returns config }

        GitConfigPropertiesProvider(repository, setOf("git.remote.origin.url")).get() shouldBe
            mapOf("git.remote.origin.url" to url)
    }

    "resolves git config properties (remote origin with credentials)" {

        every { storedConfig.getString("user", null, "email") } returns "john.smith@gradlemail.com"
        every { storedConfig.getString("user", null, "name") } returns "John Smith"
        every { storedConfig.getString("remote", "origin", "url") } returns "https://name:password@github.com/hndrs/gradle-git-properties-plugin.git"

        underTest.get() shouldBe mapOf(
            "git.build.user.email" to "john.smith@gradlemail.com",
            "git.build.user.name" to "John Smith",
            "git.remote.origin.url" to "https://github.com/hndrs/gradle-git-properties-plugin.git"
        )
    }

    "resolves git config properties (remote with git/ssh )" {

        every { storedConfig.getString("user", null, "email") } returns "john.smith@gradlemail.com"
        every { storedConfig.getString("user", null, "name") } returns "John Smith"
        every { storedConfig.getString("remote", "origin", "url") } returns "git@github.com/hndrs/gradle-git-properties-plugin.git"

        underTest.get() shouldBe mapOf(
            "git.build.user.email" to "john.smith@gradlemail.com",
            "git.build.user.name" to "John Smith",
            "git.remote.origin.url" to "git@github.com/hndrs/gradle-git-properties-plugin.git"
        )
    }

    fun origin(url: String): Any? {
        every { storedConfig.getString("user", null, any()) } returns null
        every { storedConfig.getString("remote", "origin", "url") } returns url
        return underTest.get()["git.remote.origin.url"]
    }

    "removes encoded credentials and URL parameters without changing the path" {
        origin("https://name:p%40ss@host.example:8443/name/@repo%20one.git?token=secret#fragment") shouldBe
            "https://host.example:8443/name/@repo%20one.git"
        origin("https://team@host.example/team/project.git") shouldBe "https://host.example/team/project.git"
        origin("https://host.example/repo.git?token=secret") shouldBe "https://host.example/repo.git"
    }

    "preserves SCP and SSH remotes" {
        origin("git@github.com:hndrs/repo.git") shouldBe "git@github.com:hndrs/repo.git"
        origin("github.com:hndrs/repo.git") shouldBe "github.com:hndrs/repo.git"
        origin("ssh://git@host.example:2222/team/repo.git") shouldBe "ssh://git@host.example:2222/team/repo.git"
    }

    "strips SSH passwords and retains the port and path" {
        origin("ssh://git:p%40ss@host.example:2222/team/repo.git") shouldBe "ssh://host.example:2222/team/repo.git"
    }

    "omits malformed URLs with ambiguous credentials" {
        origin("https://user:pass@bad@host.example/repo.git") shouldBe null
    }

    "resolves git config properties (with unrecognized data)" {

        every { storedConfig.getString("user", null, "email") } returns "john.smith@gradlemail.com"
        every { storedConfig.getString("user", null, "name") } returns "John Smith"
        every { storedConfig.getString("remote", "origin", "url") } returns "someUnrelatedString"

        underTest.get() shouldBe mapOf(
            "git.build.user.email" to "john.smith@gradlemail.com",
            "git.build.user.name" to "John Smith",
            "git.remote.origin.url" to "someUnrelatedString"
        )
    }

    "resolves git config properties (with exception on parsing data)" {

        every { storedConfig.getString("user", null, "email") } returns "john.smith@gradlemail.com"
        every { storedConfig.getString("user", null, "name") } returns "John Smith"
        every { storedConfig.getString("remote", "origin", "url") } returns "https>"

        underTest.get() shouldBe mapOf(
            "git.build.user.email" to "john.smith@gradlemail.com",
            "git.build.user.name" to "John Smith",
            "git.remote.origin.url" to null
        )
    }
})
