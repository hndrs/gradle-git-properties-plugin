package io.hndrs.gradle.plugin.git.properties

import io.hndrs.gradle.plugin.git.properties.data.BuildHostPropertiesProvider
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.verify
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.PersonIdent
import org.gradle.api.GradleException
import org.gradle.kotlin.dsl.withType
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Test

class GenerateGitPropertiesPluginTest {

    val project = ProjectBuilder.builder().build().also {
        it.plugins.apply(GitPropertiesPlugin::class.java)
    }

    @Test
    fun `generate properties task is configured`() {
        assertSoftly(project.tasks.withType<GenerateGitPropertiesTask>().first()) {
            this.dotGitDirectory.asFile.orNull shouldNotBe null
            this.output.asFile.orNull shouldNotBe null
        }
    }

    private fun createRepository() {
        val author = PersonIdent("Tester", "test@example.org")
        Git.init().setDirectory(project.projectDir).call().use { git ->
            git.commit().setAllowEmpty(true).setSign(false).setMessage("First")
                .setAuthor(author).setCommitter(author).call()
        }
    }

    @Test
    fun `excluding the build host skips hostname lookup`() {
        createRepository()
        val task = project.tasks.withType<GenerateGitPropertiesTask>().first()
        task.excludeKeys.add("git.build.host")
        mockkConstructor(BuildHostPropertiesProvider::class) {
            every { anyConstructed<BuildHostPropertiesProvider>().get() } throws java.net.UnknownHostException()
            task.contents.get() shouldContain "git.commit.id="
        }
    }

    @Test
    fun `the task input includes the current build host`() {
        createRepository()
        mockkConstructor(BuildHostPropertiesProvider::class) {
            for (host in listOf("runner-one", "runner-two")) {
                every { anyConstructed<BuildHostPropertiesProvider>().get() } returns mapOf("git.build.host" to host)
                val task = project.tasks.register(host, GenerateGitPropertiesTask::class.java).get()
                task.inputs.properties.getValue("contents").toString() shouldContain "git.build.host=$host"
            }
        }
    }

    @Test
    fun `closes the repository when reading Git metadata fails`() {
        val task = project.tasks.withType<GenerateGitPropertiesTask>().first()
        val directory = task.dotGitDirectory.get().asFile
        val git = mockk<Git>(relaxUnitFun = true)
        every { git.repository } throws IllegalStateException("Cannot read repository")

        mockkStatic(Git::class) {
            every { Git.open(directory) } returns git
            shouldThrow<GradleException> { task.generateGitProperties() }
            verify(exactly = 1) { git.close() }
        }
    }
}
