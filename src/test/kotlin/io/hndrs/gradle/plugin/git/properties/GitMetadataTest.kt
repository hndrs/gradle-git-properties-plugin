package io.hndrs.gradle.plugin.git.properties

import io.kotest.assertions.assertSoftly
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotBeBlank
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.PersonIdent
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import java.time.Instant

class GitMetadataTest : StringSpec({
    "providers use the selected checkout and extension settings independently of file filters" {
        val extension = createExtension()
        val metadata = extension.metadata
        val directory = extension.dotGitDirectory.get().dir("../other")
        extension.dotGitDirectory.set(directory.dir(".git"))
        extension.includeKeys.add("git.branch")
        extension.excludeKeys.add("git.commit.id")
        extension.commitIdAbbrevLength.set(12)
        extension.branchName.set("release")
        val author = PersonIdent("Developer", "dev@example.org")
        val timestamp = Instant.parse("2040-01-01T10:00:00Z")
        val committer = PersonIdent(author, timestamp)
        val commit = Git.init().setDirectory(directory.asFile).call().use { git ->
            git.repository.config.apply {
                setString("remote", "origin", "url", "https://user@example.org/repo")
                setString("user", null, "name", "Builder")
                setString("user", null, "email", "build@example.org")
                save()
            }
            git.commit().setAuthor(author).setCommitter(committer).setAllowEmpty(true).setSign(false)
                .setMessage("Subject\n\nBody").call().also {
                    git.tag().setName("v1,preview").setAnnotated(false).call()
                }
        }
        assertSoftly(metadata) {
            branch.get() shouldBe "release"
            tags.get() shouldBe listOf("v1,preview")
            closestTag.name.get() shouldBe "v1,preview"
            closestTag.commitCount.get() shouldBe 0
            remote.originUrl.get() shouldBe "https://example.org/repo"
            build.host.get().shouldNotBeBlank()
            build.user.name.get() shouldBe "Builder"
            build.user.email.get() shouldBe "build@example.org"
        }
        assertSoftly(metadata.commit) {
            id.get() shouldBe commit.name
            idAbbrev.get() shouldBe commit.name.take(12)
            idDescribe.get() shouldBe "v1,preview"
            time.get() shouldBe timestamp
            signed.get() shouldBe false
            message.short.get() shouldBe "Subject"
            message.full.get() shouldBe "Subject\n\nBody"
            user.name.get() shouldBe "Developer"
            user.email.get() shouldBe "dev@example.org"
        }
    }

    "unavailable fields are absent and support provider fallbacks" {
        val extension = createExtension()
        val author = PersonIdent("Developer", "dev@example.org")
        Git.init().setDirectory(extension.dotGitDirectory.asFile.get().parentFile).call().use {
            it.commit().setAuthor(author).setCommitter(author).setAllowEmpty(true).setSign(false).setMessage("First").call()
        }
        assertSoftly(extension.metadata) {
            tags.orNull shouldBe null
            closestTag.name.orElse("untagged").get() shouldBe "untagged"
            closestTag.commitCount.orNull shouldBe null
            commit.idDescribe.orNull shouldBe null
            remote.originUrl.orNull shouldBe null
        }
    }

    "missing repositories only fail on demand and respect continueOnError" {
        val strict = createExtension().metadata.commit.id
        shouldThrow<GradleException> { strict.get() }
        val optional = createExtension()
        optional.continueOnError.set(true)
        optional.metadata.commit.id.orNull shouldBe null
    }
})

private fun createExtension(): GitPropertiesExtension {
    val project = ProjectBuilder.builder().build()
    project.plugins.apply(GitPropertiesPlugin::class.java)
    return project.extensions.getByType(GitPropertiesExtension::class.java)
}
