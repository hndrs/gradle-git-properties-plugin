package io.hndrs.gradle.plugin.git.properties.data

internal class GitPropertiesProviderChain(
    private val providers: Set<GitPropertyProvider>,
    private val partial: Boolean = false
) : GitPropertyProvider {
    override fun get(): Map<String, Any?> = buildMap {
        for (provider in providers) readPart(partial) { putAll(provider.get()) }
    }
}

// Reports distinguish a failed lookup (absent key) from a successful lookup with no value (null).
// Generation and metadata providers propagate the failure to the configured error handler.
internal inline fun readPart(partial: Boolean, read: () -> Unit) {
    try {
        read()
    } catch (failure: Exception) {
        if (!partial) throw failure
    }
}
