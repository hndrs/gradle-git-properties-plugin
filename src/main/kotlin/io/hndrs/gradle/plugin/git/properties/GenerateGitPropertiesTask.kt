package io.hndrs.gradle.plugin.git.properties

import io.hndrs.gradle.plugin.git.properties.data.BuildHostPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitBranchPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitConfigPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitLogPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitPropertiesProviderChain
import org.eclipse.jgit.api.Git
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.TaskExecutionException
import org.gradle.api.tasks.options.Option
import javax.inject.Inject

@CacheableTask
abstract class GenerateGitPropertiesTask @Inject constructor(
    providers: ProviderFactory
) : DefaultTask() {

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val dotGitDirectory: DirectoryProperty

    @get:Input
    @get:Option(option = "continue-on-error", description = "Continue the build on generation failure")
    abstract val continueOnError: Property<Boolean>

    @get:Internal
    @get:Option(option = "branch-name", description = "Override the detected branch name")
    abstract val branchName: Property<String>

    @get:Input
    @get:Optional
    val effectiveBranch: Provider<String> = branchName.orElse(
        providers.of(GitBranchPropertiesProvider.CiBranch::class.java) {}
    )

    @get:OutputFile
    abstract val output: RegularFileProperty

    init {
        dotGitDirectory.convention(project.isolated.rootProject.projectDirectory.dir(".git"))
        output.convention(project.layout.buildDirectory.file("resources/main/git.properties"))
        continueOnError.convention(false)
    }

    @TaskAction
    fun generateGitProperties() {
        runCatching {
            val properties = Git.open(dotGitDirectory.asFile.get()).use { git ->
                GitPropertiesProviderChain.of(
                    GitBranchPropertiesProvider(git, effectiveBranch.orNull),
                    GitConfigPropertiesProvider(git),
                    GitLogPropertiesProvider(git),
                    BuildHostPropertiesProvider(),
                ).get()
            }

            PropertiesFileWriter(properties).writeTo(output.asFile.get())

        }.onFailure {
            if (continueOnError.get()) {
                logger.error(
                    """
                        Execution failed for task ':generateGitProperties' but continuing build with --continue-on-error
                        > ${it.message}
                    """.trimIndent()
                )
            } else {
                throw TaskExecutionException(this, it)
            }

        }
    }
}
