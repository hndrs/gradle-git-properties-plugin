package io.hndrs.gradle.plugin.git.properties.data

import java.net.InetAddress

internal class BuildHostPropertiesProvider : GitPropertyProvider {

    override fun get(): Map<String, Any?> {
        return mapOf(GIT_BUILD_HOST to InetAddress.getLocalHost().hostName)
    }

    companion object {
        const val GIT_BUILD_HOST = "git.build.host"
    }
}
