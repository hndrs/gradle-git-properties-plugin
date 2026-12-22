package io.hndrs.gradle.plugin.git.properties.data

internal fun interface GitPropertyProvider {

    fun get(): Map<String, Any?>
}
