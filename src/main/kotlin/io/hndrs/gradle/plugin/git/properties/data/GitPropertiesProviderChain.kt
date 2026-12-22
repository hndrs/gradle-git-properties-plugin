package io.hndrs.gradle.plugin.git.properties.data

class GitPropertiesProviderChain internal constructor(
    private val providers: Set<GitPropertyProvider>
) : GitPropertyProvider {
    override fun get(): Map<String, Any?> = buildMap {
        for (provider in providers) putAll(provider.get())
    }

    companion object {
        fun of(vararg providers: GitPropertyProvider): GitPropertiesProviderChain {
            return GitPropertiesProviderChain(providers.toSet())
        }
    }
}
