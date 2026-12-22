package io.hndrs.gradle.plugin.git.properties.data

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.eclipse.jgit.api.DescribeCommand
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.PersonIdent
import org.eclipse.jgit.revwalk.RevCommit
import java.time.Instant
import java.time.temporal.ChronoUnit

class GitLogPropertiesProviderTest : StringSpec({

    val testSHA = "beb5061f94f29901609ab3f5ab427ea18a8b85871fca519a9c0713ad99a53abd"
    val testCommitTime = Instant.now().truncatedTo(ChronoUnit.SECONDS)
    val testAuthor = PersonIdent("John Smith", "john.smith@gradlemail.com")
    val testFullMessage = """
                                Full Message
                    
                                    Another Nice Message
                                """.trimIndent()

    val git = mockk<Git>() {
        every { repository.refDatabase.getRefsByPrefix("refs/tags/") } returns emptyList()
        every { log().setMaxCount(1).call() } returns listOf(
            mockk<RevCommit> {
                every { name } returns testSHA
                every { rawGpgSignature } returns ByteArray(0)
                every { fullMessage } returns testFullMessage
                every { shortMessage } returns testFullMessage.lines().first()
                every { commitTime } returns testCommitTime.epochSecond.toInt()
                every { authorIdent } returns testAuthor
            }
        )
    }


    val underTest = GitLogPropertiesProvider(git)

    "selecting only the commit ID skips the other commit fields" {
        val commit = mockk<RevCommit> { every { name } returns testSHA }
        val repository = mockk<Git> { every { log().setMaxCount(1).call() } returns listOf(commit) }

        GitLogPropertiesProvider(repository, setOf("git.commit.id")).get() shouldBe mapOf("git.commit.id" to testSHA)
    }

    "all three description fields share a single describe call" {
        val commit = mockk<RevCommit>()
        val command = mockk<DescribeCommand> {
            every { setTarget(commit) } returns this
            every { setTags(true) } returns this
            every { setLong(true) } returns this
            every { call() } returns "release-rc-1-12-gabc1234"
        }
        val repository = mockk<Git> {
            every { log().setMaxCount(1).call() } returns listOf(commit)
            every { repository.refDatabase.getRefsByPrefix("refs/tags/") } returns listOf(mockk())
            every { describe() } returns command
        }
        val expected = mapOf(
            "git.commit.id.describe" to "release-rc-1-12-gabc1234",
            "git.closest.tag.name" to "release-rc-1",
            "git.closest.tag.commit.count" to 12
        )
        GitLogPropertiesProvider(repository, expected.keys).get() shouldBe expected
        verify(exactly = 1) { command.call() }
    }

    "resolves commit properties without walking history when there are no tags" {
        underTest.get() shouldBe mapOf(
            "git.commit.id" to testSHA,
            "git.commit.id.describe" to null,
            "git.closest.tag.name" to null,
            "git.closest.tag.commit.count" to null,
            "git.tags" to null,
            "git.commit.id.abbrev" to testSHA.substring(0, 7),
            "git.commit.message.full" to testFullMessage,
            "git.commit.message.short" to testFullMessage.lines().first(),
            "git.commit.time" to testCommitTime,
            "git.commit.user.email" to testAuthor.emailAddress,
            "git.commit.user.name" to testAuthor.name,
            "git.commit.signed" to true,
        )
        verify(exactly = 1) { git.repository.refDatabase.getRefsByPrefix("refs/tags/") }
    }

})