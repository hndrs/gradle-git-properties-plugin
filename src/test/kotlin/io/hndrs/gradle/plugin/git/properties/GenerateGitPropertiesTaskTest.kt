package io.hndrs.gradle.plugin.git.properties

import io.hndrs.gradle.plugin.git.properties.data.BuildHostPropertiesProvider
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.verify
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.PersonIdent
import org.gradle.testfixtures.ProjectBuilder
import java.net.UnknownHostException

class GenerateGitPropertiesTaskTest : StringSpec({
    "the generator follows the extension even after task realisation" {
        val task = createTaskWithCommit()
        val extension = task.project.extensions.getByType(GitPropertiesExtension::class.java)
        val root = task.project.projectDir
        assertSoftly {
            extension.continueOnError.get() shouldBe false
            extension.branchName.orNull shouldBe null
            extension.dotGitDirectory.get().asFile shouldBe root.resolve(".git")
            task.output.get().asFile shouldBe root.resolve("build/generated/resources/git/git.properties")
        }

        extension.branchName.set("release")
        extension.output.set(root.resolve("custom/git.properties"))
        assertSoftly {
            task.contents.get() shouldContain "git.branch=release"
            task.output.get().asFile shouldBe root.resolve("custom/git.properties")
            shouldThrow<IllegalStateException> { task.contents.set("other") }
            shouldThrow<IllegalStateException> { task.output.set(root.resolve("other.properties")) }
        }
    }

    "excluding the build host skips hostname lookup" {
        val task = createTaskWithCommit()
        task.project.extensions.getByType(GitPropertiesExtension::class.java).excludeKeys.add("git.build.host")
        mockkConstructor(BuildHostPropertiesProvider::class) {
            every { anyConstructed<BuildHostPropertiesProvider>().get() } throws UnknownHostException()
            task.contents.get() shouldContain "git.commit.id="
        }
    }

    "only resolving the host provider looks up an excluded hostname" {
        mockkConstructor(BuildHostPropertiesProvider::class) {
            every { anyConstructed<BuildHostPropertiesProvider>().get() } returns mapOf("git.build.host" to "runner")
            val task = createTaskWithCommit()
            val extension = task.project.extensions.getByType(GitPropertiesExtension::class.java)
            extension.excludeKeys.add("git.build.host")
            val host = extension.metadata.build.host
            task.contents.get() shouldContain "git.commit.id=${extension.metadata.commit.id.get()}"
            verify(exactly = 0) { anyConstructed<BuildHostPropertiesProvider>().get() }

            host.get() shouldBe "runner"
            verify(exactly = 1) { anyConstructed<BuildHostPropertiesProvider>().get() }
        }
    }

    "hostname failure affects only the host in a report and still fails generation" {
        val task = createTaskWithCommit()
        mockkConstructor(BuildHostPropertiesProvider::class) {
            val hostFailure = UnknownHostException()
            every { anyConstructed<BuildHostPropertiesProvider>().get() } throws hostFailure
            Git.open(task.project.projectDir).use { git ->
                val snapshot = collectMetadata(git, supportedKeys, 7, "main", partial = true)
                assertSoftly(snapshot.values) {
                    containsKey("git.build.host") shouldBe false
                    this["git.branch"] shouldBe "main"
                    containsKey("git.commit.id") shouldBe true
                }
            }
            val failure = shouldThrow<RuntimeException> { task.generateGitProperties() }
            generateSequence<Throwable>(failure) { it.cause }.last() shouldBe hostFailure
        }
    }

    "the task input includes the current build host" {
        mockkConstructor(BuildHostPropertiesProvider::class) {
            for (host in listOf("runner-one", "runner-two")) {
                every { anyConstructed<BuildHostPropertiesProvider>().get() } returns mapOf("git.build.host" to host)
                val hostTask = createTaskWithCommit()
                hostTask.inputs.properties.getValue("contents").toString() shouldContain "git.build.host=$host"
            }
        }
    }

    "closes the repository when reading Git metadata fails" {
        val task = createTask()
        val directory = task.project.projectDir.resolve(".git")
        val git = mockk<Git>(relaxUnitFun = true)
        val readFailure = IllegalStateException("Cannot read repository")
        every { git.repository } throws readFailure

        mockkStatic(Git::class) {
            every { Git.open(directory) } returns git
            val failure = shouldThrow<RuntimeException> { task.generateGitProperties() }
            generateSequence<Throwable>(failure) { it.cause }.last() shouldBe readFailure
            verify(exactly = 1) { git.close() }
        }
    }
})

private fun createTask(): GenerateGitPropertiesTask {
    val project = ProjectBuilder.builder().build()
    project.plugins.apply(GitPropertiesPlugin::class.java)
    return project.tasks.named("generateGitProperties", GenerateGitPropertiesTask::class.java).get()
}

private fun createTaskWithCommit(): GenerateGitPropertiesTask {
    val task = createTask()
    val author = PersonIdent("Tester", "test@example.org")
    Git.init().setDirectory(task.project.projectDir).call().use { git ->
        git.commit().setAllowEmpty(true).setSign(false).setMessage("First")
            .setAuthor(author).setCommitter(author).call()
    }
    return task
}
