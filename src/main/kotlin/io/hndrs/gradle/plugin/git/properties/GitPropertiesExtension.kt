package io.hndrs.gradle.plugin.git.properties

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty

internal const val DEFAULT_COMMIT_ID_ABBREV_LENGTH = 7

interface GitPropertiesExtension {
    /** Git directory or pointer file. Defaults to .git in the Gradle root project. */
    val dotGitDirectory: DirectoryProperty

    /** Number of characters in git.commit.id.abbrev, from 2 to 40. Defaults to 7. */
    val commitIdAbbrevLength: Property<Int>

    /** Include git.properties in the main resources by default. Manual generation is always available. */
    val includeInResources: Property<Boolean>

    /** Exact property names to generate. An empty set includes all available properties. */
    val includeKeys: SetProperty<String>

    /** Exact property names to omit, even when explicitly included. */
    val excludeKeys: SetProperty<String>
}
