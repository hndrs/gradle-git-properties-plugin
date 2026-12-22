package io.hndrs.gradle.plugin.git.properties

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.options.Option
import java.nio.file.Files
import javax.inject.Inject

@CacheableTask
abstract class GenerateGitPropertiesTask @Inject constructor(
    providers: ProviderFactory
) : DefaultTask() {

    @get:Internal
    abstract val dotGitDirectory: DirectoryProperty

    @get:Internal
    @get:Option(option = "continue-on-error", description = "Continue the build on generation failure")
    abstract val continueOnError: Property<Boolean>

    @get:Internal
    abstract val branchName: Property<String>

    @get:Internal
    internal abstract val branchFromOption: Property<Boolean>

    @Option(option = "branch-name", description = "Override the detected branch name")
    internal fun overrideBranch(value: String) {
        branchName.set(value)
        branchFromOption.set(value.isNotBlank())
    }

    @get:Internal
    abstract val commitIdAbbrevLength: Property<Int>

    @get:Internal
    abstract val includeKeys: SetProperty<String>

    @get:Internal
    abstract val excludeKeys: SetProperty<String>

    @get:OutputFile
    abstract val output: RegularFileProperty

    init {
        commitIdAbbrevLength.convention(DEFAULT_COMMIT_ID_ABBREV_LENGTH)
        continueOnError.convention(false)
    }

    // Snapshot the contents once, including Git configuration outside .git and the build host.
    @get:Input
    @get:Optional
    val contents: Provider<String> = providers.of(GitPropertiesSource::class.java) {
        parameters.directory.set(dotGitDirectory)
        parameters.branch.set(branchName)
        parameters.commitIdAbbrevLength.set(commitIdAbbrevLength)
        parameters.includeKeys.set(includeKeys)
        parameters.excludeKeys.set(excludeKeys)
        parameters.continueOnError.set(continueOnError)
    }.map(::renderProperties)

    @TaskAction
    fun generateGitProperties() {
        val file = output.get().asFile
        val text = contents.orNull
        if (text == null) {
            Files.deleteIfExists(file.toPath())
        } else {
            file.writeText(text)
        }
    }
}
