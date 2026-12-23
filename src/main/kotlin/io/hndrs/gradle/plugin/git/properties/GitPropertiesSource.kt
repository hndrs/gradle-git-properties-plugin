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
import org.gradle.api.provider.Provider
import org.gradle.api.provider.SetProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.io.File
import java.time.Instant

internal val supportedKeys = GitLogPropertiesProvider.supportedKeys + GitConfigPropertiesProvider.supportedKeys +
    GitBranchPropertiesProvider.GIT_BRANCH + BuildHostPropertiesProvider.GIT_BUILD_HOST

internal abstract class GitPropertiesSource : ValueSource<Map<String, Any?>, GitPropertiesSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        val directory: DirectoryProperty
        val commitIdAbbrevLength: Property<Int>
        val includeKeys: SetProperty<String>
        val excludeKeys: SetProperty<String>
        val continueOnError: Property<Boolean>
    }

    override fun obtain(): Map<String, Any?>? {
        val length = validatedAbbrevLength(parameters.commitIdAbbrevLength.get())
        val keys = selectedKeys(parameters.includeKeys.get(), parameters.excludeKeys.get())
        if (keys.isEmpty()) return emptyMap()

        return readGit(parameters.directory.get().asFile, parameters.continueOnError.get()) { git ->
            val metadata = collectMetadata(git, keys, length, null)
            // Gradle 9.0 cannot serialise Instant in a configuration cache value source.
            metadata.values.mapValues { (_, value) ->
                if (value is Instant) value.toString() else value
            }
        }
    }
}

// ValueSource parameters do not carry task dependencies. Keep the branch producer in the provider chain.
internal fun Provider<Map<String, Any?>>.withBranch(branch: Provider<String>): Provider<Map<String, Any?>> =
    zip(branch.orElse("")) { values, override ->
        val key = GitBranchPropertiesProvider.GIT_BRANCH
        if (key in values && override.isNotBlank()) values + (key to override) else values
    }

internal fun validatedAbbrevLength(length: Int): Int {
    require(length in 2..40) { "commitIdAbbrevLength must be between 2 and 40, got $length" }
    return length
}

internal fun selectedKeys(included: Set<String>, excluded: Set<String>): Set<String> {
    val unknown = (included + excluded) - supportedKeys
    require(unknown.isEmpty()) { "Unknown git.properties keys: ${unknown.sorted().joinToString()}" }
    return included.ifEmpty { supportedKeys } - excluded
}

internal fun <T> readGit(directory: File, continueOnError: Boolean, read: (Git) -> T): T? {
    // JGit follows a worktree or submodule's .git pointer when opened from its parent.
    val location = if (directory.name == ".git" && directory.isFile) directory.parentFile else directory
    return try {
        Git.open(location).use(read)
    } catch (failure: Exception) {
        val message = "Cannot read Git metadata at $directory. Check dotGitDirectory and ensure HEAD has a commit."
        if (!continueOnError) throw GradleException(message, failure)
        Logging.getLogger(GitPropertiesSource::class.java).warn("$message Skipping Git metadata.")
        null
    }
}

internal class GitSnapshot(val values: Map<String, Any?>, val branchSource: String?)

internal fun collectMetadata(
    git: Git,
    keys: Set<String>,
    length: Int,
    branch: String?,
    partial: Boolean = false
): GitSnapshot {
    val branchProvider = if (GitBranchPropertiesProvider.GIT_BRANCH in keys) {
        GitBranchPropertiesProvider(git, branch)
    } else null
    val providers = buildSet<GitPropertyProvider> {
        branchProvider?.let { add(it) }
        add(GitConfigPropertiesProvider(git, keys, partial))
        add(GitLogPropertiesProvider(git, keys, length, partial))
        if (BuildHostPropertiesProvider.GIT_BUILD_HOST in keys) add(BuildHostPropertiesProvider())
    }
    val values = GitPropertiesProviderChain(providers, partial).get()
    val source = if (GitBranchPropertiesProvider.GIT_BRANCH in values) branchProvider?.resolved?.source else null
    return GitSnapshot(values, source)
}
