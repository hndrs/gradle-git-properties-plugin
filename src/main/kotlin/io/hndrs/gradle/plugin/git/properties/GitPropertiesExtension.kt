package io.hndrs.gradle.plugin.git.properties

import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty

interface GitPropertiesExtension {
    /** Include git.properties in the main resources by default. Manual generation is always available. */
    val includeInResources: Property<Boolean>

    /** Exact property names to generate. An empty set includes all available properties. */
    val includeKeys: SetProperty<String>

    /** Exact property names to omit, even when explicitly included. */
    val excludeKeys: SetProperty<String>
}
