package io.hndrs.gradle.plugin.git.properties.data

import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.Config
import java.net.URI
import java.net.URISyntaxException

internal class GitConfigPropertiesProvider(
    private val git: Git,
    private val keys: Set<String>,
    private val partial: Boolean = false
) : GitPropertyProvider {

    override fun get(): Map<String, Any?> {
        val selected = fields.filterKeys { it in keys }
        if (selected.isEmpty()) return emptyMap()
        val config = git.repository.config.also { it.load() }
        return buildMap {
            for ((key, read) in selected) readMetadataPart(partial, key) { put(key, read(config)) }
        }
    }

    companion object {
        private val fields = mapOf<String, (Config) -> String?>(
            "git.build.user.email" to { it.getString("user", null, "email") },
            "git.build.user.name" to { it.getString("user", null, "name") },
            "git.remote.origin.url" to { it.getString("remote", "origin", "url")?.sanitise() },
        )
        val supportedKeys = fields.keys
    }
}

private val SCP_REMOTE = Regex("""[^\s/:@]+@[^\s/:@]+:.+""")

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
