package io.hndrs.gradle.plugin.git.properties.data

import org.eclipse.jgit.api.Git
import java.net.URI
import java.net.URISyntaxException

class GitConfigPropertiesProvider(
    private val git: Git
) : GitPropertyProvider {

    override fun get(): Map<String, Any?> {
        return git.repository.config.also {
            it.load()
        }.let {
            mapOf(
                GIT_BUILD_USER_EMAIL to it.getString("user", null, "email"),
                GIT_BUILD_USER_NAME to it.getString("user", null, "name"),
                GIT_REMOTE_ORIGIN_URL to it.getString("remote", "origin", "url")?.sanitise()
            )
        }
    }

    private fun String.sanitise(): String? {
        val remote = substringBefore('?').substringBefore('#')
        // Git's user@host:path syntax isn't a URI.
        if (SCP_REMOTE.matches(remote)) return remote

        val uri = try {
            URI(remote)
        } catch (_: URISyntaxException) {
            return null
        }
        if (uri.rawAuthority == null) {
            // Keep local paths and host:path remotes, but omit ambiguous user info.
            return remote.takeIf { uri.scheme == null || '@' !in it }
        }
        if (uri.host == null) return null

        // Keep SSH login names. Strip credentials only from the authority, never the path.
        val keepLogin = uri.scheme.equals("ssh", ignoreCase = true) && uri.userInfo?.contains(':') != true
        val authority = if (keepLogin) uri.rawAuthority else uri.rawAuthority.substringAfterLast('@')
        val scheme = uri.scheme?.let { "$it:" }.orEmpty()
        return "$scheme//$authority${uri.rawPath}"
    }

    companion object {
        private val SCP_REMOTE = Regex("""[^\s/:@]+@[^\s/:@]+:.+""")
        private const val GIT_REMOTE_ORIGIN_URL = "git.remote.origin.url"
        private const val GIT_BUILD_USER_EMAIL = "git.build.user.email"
        private const val GIT_BUILD_USER_NAME = "git.build.user.name"
    }
}
