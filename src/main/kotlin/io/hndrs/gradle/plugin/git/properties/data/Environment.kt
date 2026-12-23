package io.hndrs.gradle.plugin.git.properties.data

internal fun interface Environment {
    operator fun get(name: String): String?
}

internal object SystemEnvironment : Environment {
    override fun get(name: String): String? = System.getenv(name)
}
