package io.hndrs.gradle.plugin.git.properties

import io.kotest.assertions.assertSoftly
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldNotBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.verify
import org.eclipse.jgit.api.Git
import org.gradle.api.tasks.TaskExecutionException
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

    @Test
    fun `closes the repository when reading Git metadata fails`() {
        val task = project.tasks.withType<GenerateGitPropertiesTask>().first()
        val directory = task.dotGitDirectory.get().asFile
        val git = mockk<Git>(relaxUnitFun = true)
        every { git.repository } throws IllegalStateException("Cannot read repository")

        mockkStatic(Git::class) {
            every { Git.open(directory) } returns git
            shouldThrow<TaskExecutionException> { task.generateGitProperties() }
            verify(exactly = 1) { git.close() }
        }
    }
}
