package io.hndrs.gradle.plugin.git.properties.data

internal class GitPropertiesProviderChain(
    private val providers: Set<GitPropertyProvider>
) : GitPropertyProvider {
    override fun get(): Map<String, Any?> = buildMap {
        for (provider in providers) putAll(provider.get())
    }
}
