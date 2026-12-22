package io.hndrs.gradle.plugin.git.properties

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.provider.SetProperty
import javax.inject.Inject

internal const val DEFAULT_COMMIT_ID_ABBREV_LENGTH = 7

abstract class GitPropertiesExtension @Inject constructor(providers: ProviderFactory) {
    /** Read Git values independently of file generation and key selection. */
    val metadata = GitMetadata(providers, this)

    /** Git directory or pointer file. Defaults to .git in the Gradle root project. */
    abstract val dotGitDirectory: DirectoryProperty

    /** Generated file. Defaults to generated/resources/git/git.properties under the build directory. */
    abstract val output: RegularFileProperty

    /** Override CI and local branch detection. The --branch-name option takes precedence. */
    abstract val branchName: Property<String>

    /** Continue without the generated file if Git metadata cannot be read. Defaults to false. */
    abstract val continueOnError: Property<Boolean>

    /** Number of characters in git.commit.id.abbrev, from 2 to 40. Defaults to 7. */
    abstract val commitIdAbbrevLength: Property<Int>

    /** Tag name globs for describe and closest tag values. Empty accepts all tags. */
    abstract val tagMatch: SetProperty<String>

    /** Include git.properties in the main resources by default. Manual generation is always available. */
    abstract val includeInResources: Property<Boolean>

    /** Exact property names to generate. An empty set includes all available properties. */
    abstract val includeKeys: SetProperty<String>

    /** Exact property names to omit, even when explicitly included. */
    abstract val excludeKeys: SetProperty<String>
}
