package io.hndrs.gradle.plugin.git.properties

import io.hndrs.gradle.plugin.git.properties.data.BuildHostPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitBranchPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitConfigPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitLogPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitPropertiesProviderChain
import org.eclipse.jgit.api.Git
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.logging.Logging
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

internal abstract class GitPropertiesSource : ValueSource<String, GitPropertiesSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        val directory: DirectoryProperty
        val branch: Property<String>
        val continueOnError: Property<Boolean>
    }

    override fun obtain(): String? {
        val directory = parameters.directory.get().asFile
        // JGit follows a worktree or submodule's .git pointer when opened from its parent.
        val location = if (directory.name == ".git" && directory.isFile) directory.parentFile else directory
        return try {
            Git.open(location).use { git ->
                val properties = GitPropertiesProviderChain.of(
                    GitBranchPropertiesProvider(git, parameters.branch.orNull),
                    GitConfigPropertiesProvider(git),
                    GitLogPropertiesProvider(git),
                    BuildHostPropertiesProvider(),
                ).get()
                PropertiesFileWriter(properties).render()
            }
        } catch (failure: Exception) {
            val message = "Cannot read Git metadata at $directory. Check dotGitDirectory and ensure HEAD has a commit."
            if (!parameters.continueOnError.get()) throw GradleException(message, failure)
            Logging.getLogger(javaClass).warn("$message Skipping git.properties.")
            null
        }
    }
}
