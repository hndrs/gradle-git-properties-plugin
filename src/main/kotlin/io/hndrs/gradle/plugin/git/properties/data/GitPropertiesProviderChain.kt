package io.hndrs.gradle.plugin.git.properties.data

import org.slf4j.LoggerFactory

private val logger = LoggerFactory.getLogger(GitPropertiesProviderChain::class.java)

internal class GitPropertiesProviderChain(
    private val providers: Set<GitPropertyProvider>,
    private val partial: Boolean = false
) : GitPropertyProvider {
    override fun get(): Map<String, Any?> = buildMap {
        for (provider in providers) readMetadataPart(partial, provider.javaClass.simpleName) { putAll(provider.get()) }
    }
}

// Reports distinguish a failed lookup (absent key) from a successful lookup with no value (null).
// Generation and metadata providers propagate the failure to the configured error handler.
internal inline fun readMetadataPart(partial: Boolean, name: String, read: () -> Unit) {
    try {
        read()
    } catch (failure: Exception) {
        if (!partial) throw failure
        logger.debug("Could not read Git metadata for $name", failure)
    }
}
