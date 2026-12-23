package io.hndrs.gradle.plugin.git.properties

import io.hndrs.gradle.plugin.git.properties.data.BuildHostPropertiesProvider.Companion.GIT_BUILD_HOST
import io.hndrs.gradle.plugin.git.properties.data.GitBranchPropertiesProvider.Companion.GIT_BRANCH
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import java.time.Instant

/** Lazy Git values for task inputs. Missing values are represented by absent providers. */
class GitMetadata internal constructor(values: MetadataProviders) {
    val branch: Provider<String> = values.value(GIT_BRANCH)
    val tags: Provider<List<String>> = values.value("git.tags")
    val closestTag = ClosestTag(values)
    val remote = Remote(values)
    val build = Build(values)
    val commit = Commit(values)

    class Commit internal constructor(values: MetadataProviders) {
        val id: Provider<String> = values.value("git.commit.id")
        val idAbbrev: Provider<String> = values.value("git.commit.id.abbrev")
        val idDescribe: Provider<String> = values.value("git.commit.id.describe")
        val time: Provider<Instant> = values.value<String>("git.commit.time").map(Instant::parse)
        val signed: Provider<Boolean> = values.value("git.commit.signed")
        val message = Message(values)
        val user = User(values, "git.commit.user")
    }

    class Message internal constructor(values: MetadataProviders) {
        val short: Provider<String> = values.value("git.commit.message.short")
        val full: Provider<String> = values.value("git.commit.message.full")
    }

    class User internal constructor(values: MetadataProviders, prefix: String) {
        val name: Provider<String> = values.value("$prefix.name")
        val email: Provider<String> = values.value("$prefix.email")
    }

    class ClosestTag internal constructor(values: MetadataProviders) {
        val name: Provider<String> = values.value("git.closest.tag.name")
        val commitCount: Provider<Int> = values.value("git.closest.tag.commit.count")
    }

    class Remote internal constructor(values: MetadataProviders) {
        val originUrl: Provider<String> = values.value("git.remote.origin.url")
    }

    class Build internal constructor(values: MetadataProviders) {
        val host: Provider<String> = values.value(GIT_BUILD_HOST)
        val user = User(values, "git.build.user")
    }
}

internal class MetadataProviders(
    private val providers: ProviderFactory,
    private val extension: GitPropertiesExtension
) {
    // Gradle tracks the entire ValueSource result during configuration, before map selects a field.
    inline fun <reified T : Any> value(key: String): Provider<T> = source(key).map { it[key] as T? }

    private fun source(key: String): Provider<Map<String, Any?>> {
        val values = providers.of(GitPropertiesSource::class.java) {
            parameters.directory.set(extension.dotGitDirectory)
            parameters.continueOnError.set(extension.continueOnError)
            parameters.includeKeys.add(key)
            parameters.commitIdAbbrevLength.set(extension.commitIdAbbrevLength)
        }
        return if (key == GIT_BRANCH) values.withBranch(extension.branchName) else values
    }
}
