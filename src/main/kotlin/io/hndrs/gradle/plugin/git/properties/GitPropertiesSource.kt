package io.hndrs.gradle.plugin.git.properties

import io.hndrs.gradle.plugin.git.properties.data.BuildHostPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitBranchPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitConfigPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitLogPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitPropertiesProviderChain
import io.hndrs.gradle.plugin.git.properties.data.GitPropertyProvider
import org.eclipse.jgit.api.Git
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.logging.Logging
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

private val supportedKeys = GitLogPropertiesProvider.supportedKeys + GitConfigPropertiesProvider.supportedKeys +
    GitBranchPropertiesProvider.GIT_BRANCH + BuildHostPropertiesProvider.GIT_BUILD_HOST

internal abstract class GitPropertiesSource : ValueSource<String, GitPropertiesSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        val directory: DirectoryProperty
        val branch: Property<String>
        val commitIdAbbrevLength: Property<Int>
        val includeKeys: SetProperty<String>
        val excludeKeys: SetProperty<String>
        val continueOnError: Property<Boolean>
    }

    private fun selectedKeys(): Set<String> {
        val included = parameters.includeKeys.get()
        val excluded = parameters.excludeKeys.get()
        val unknown = (included + excluded) - supportedKeys
        require(unknown.isEmpty()) { "Unknown git.properties keys: ${unknown.sorted().joinToString()}" }
        return included.ifEmpty { supportedKeys } - excluded
    }

    override fun obtain(): String? {
        val length = parameters.commitIdAbbrevLength.get()
        require(length in 2..40) { "commitIdAbbrevLength must be between 2 and 40, got $length" }
        val keys = selectedKeys()
        if (keys.isEmpty()) return ""

        val directory = parameters.directory.get().asFile
        // JGit follows a worktree or submodule's .git pointer when opened from its parent.
        val location = if (directory.name == ".git" && directory.isFile) directory.parentFile else directory
        return try {
            Git.open(location).use { git ->
                val providers = buildSet<GitPropertyProvider> {
                    if (GitBranchPropertiesProvider.GIT_BRANCH in keys) {
                        add(GitBranchPropertiesProvider(git, parameters.branch.orNull))
                    }
                    add(GitConfigPropertiesProvider(git, keys))
                    add(GitLogPropertiesProvider(git, keys, length))
                    if (BuildHostPropertiesProvider.GIT_BUILD_HOST in keys) {
                        add(BuildHostPropertiesProvider())
                    }
                }
                PropertiesFileWriter(GitPropertiesProviderChain(providers).get()).render()
            }
        } catch (failure: Exception) {
            val message = "Cannot read Git metadata at $directory. Check dotGitDirectory and ensure HEAD has a commit."
            if (!parameters.continueOnError.get()) throw GradleException(message, failure)
            Logging.getLogger(javaClass).warn("$message Skipping git.properties.")
            null
        }
    }
}
