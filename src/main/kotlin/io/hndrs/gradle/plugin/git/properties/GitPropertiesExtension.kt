package io.hndrs.gradle.plugin.git.properties

import org.gradle.api.provider.Property

interface GitPropertiesExtension {
    /** Include git.properties in the main resources by default. Manual generation is always available. */
    val includeInResources: Property<Boolean>
}
