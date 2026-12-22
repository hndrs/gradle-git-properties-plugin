package io.hndrs.gradle.plugin.git.properties

import io.hndrs.gradle.plugin.git.properties.data.BuildHostPropertiesProvider.Companion.GIT_BUILD_HOST
import io.hndrs.gradle.plugin.git.properties.data.GitBranchPropertiesProvider.Companion.GIT_BRANCH
import io.hndrs.gradle.plugin.git.properties.data.GitConfigPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitLogPropertiesProvider
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import java.time.Instant

private typealias Values = Provider<Map<String, Any?>>

/** Lazy Git values for task inputs. Missing values are represented by absent providers. */
class GitMetadata internal constructor(providers: ProviderFactory, extension: GitPropertiesExtension) {
    val branch: Provider<String>
    val tags: Provider<List<String>>
    val closestTag: ClosestTag
    val remote: Remote
    val build: Build
    val commit: Commit

    init {
        val descriptionKeys = setOf("git.commit.id.describe", "git.closest.tag.name", "git.closest.tag.commit.count")

        // Share reads within a group without making a commit ID lookup walk tag history or resolve the host.
        fun read(keys: Set<String>): Values = providers.of(GitPropertiesSource::class.java) {
            parameters.directory.set(extension.dotGitDirectory)
            parameters.continueOnError.set(extension.continueOnError)
            parameters.includeKeys.set(keys)
            parameters.commitIdAbbrevLength.set(extension.commitIdAbbrevLength)
            if (keys == descriptionKeys) parameters.tagMatch.set(extension.tagMatch)
            if (GIT_BRANCH in keys) parameters.branch.set(extension.branchName)
        }

        val description = read(descriptionKeys)
        val config = read(GitConfigPropertiesProvider.supportedKeys)
        val commitKeys = GitLogPropertiesProvider.supportedKeys - descriptionKeys - "git.tags"

        branch = read(setOf(GIT_BRANCH)).value(GIT_BRANCH)
        tags = read(setOf("git.tags")).value("git.tags")
        closestTag = ClosestTag(description)
        remote = Remote(config)
        build = Build(config, read(setOf(GIT_BUILD_HOST)))
        commit = Commit(read(commitKeys), description)
    }

    class Commit internal constructor(values: Values, description: Values) {
        val id: Provider<String> = values.value("git.commit.id")
        val idAbbrev: Provider<String> = values.value("git.commit.id.abbrev")
        val idDescribe: Provider<String> = description.value("git.commit.id.describe")
        val time: Provider<Instant> = values.value<String>("git.commit.time").map(Instant::parse)
        val signed: Provider<Boolean> = values.value("git.commit.signed")
        val message = Message(values)
        val user = User(values, "git.commit.user")
    }

    class Message internal constructor(values: Values) {
        val short: Provider<String> = values.value("git.commit.message.short")
        val full: Provider<String> = values.value("git.commit.message.full")
    }

    class User internal constructor(values: Values, prefix: String) {
        val name: Provider<String> = values.value("$prefix.name")
        val email: Provider<String> = values.value("$prefix.email")
    }

    class ClosestTag internal constructor(values: Values) {
        val name: Provider<String> = values.value("git.closest.tag.name")
        val commitCount: Provider<Int> = values.value("git.closest.tag.commit.count")
    }

    class Remote internal constructor(values: Values) {
        val originUrl: Provider<String> = values.value("git.remote.origin.url")
    }

    class Build internal constructor(config: Values, hostValues: Values) {
        val host: Provider<String> = hostValues.value(GIT_BUILD_HOST)
        val user = User(config, "git.build.user")
    }
}

private inline fun <reified T : Any> Values.value(key: String): Provider<T> = map { it[key] as T? }
