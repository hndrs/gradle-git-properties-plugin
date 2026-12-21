package io.hndrs.gradle.plugin.git.properties.data

import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.revwalk.RevCommit
import java.time.Instant

class GitLogPropertiesProvider internal constructor(
    private val git: Git,
    private val keys: Set<String>
) : GitPropertyProvider {

    constructor(git: Git) : this(git, supportedKeys)

    override fun get(): Map<String, Any?> {
        val selected = fields.filterKeys { it in keys }
        if (selected.isEmpty()) return emptyMap()
        val commit = git.log().setMaxCount(1).call().firstOrNull() ?: return emptyMap()
        val checkTags = TAGS in selected && DESCRIBE in selected
        repeat(2) {
            val metadata = CommitMetadata(git, commit)
            val properties = selected.mapValues { (_, read) -> metadata.read() }
            if (!checkTags || metadata.tagsUnchanged()) return properties
        }
        error("Git tags kept changing while reading commit metadata. Retry the build.")
    }

    companion object {
        private const val DESCRIBE = "git.commit.id.describe"
        private const val TAGS = "git.tags"
        private val fields = mapOf<String, CommitMetadata.() -> Any?>(
            "git.commit.id" to { commit.name },
            "git.commit.id.abbrev" to { commit.name.substring(0, 7) },
            DESCRIBE to { describe() },
            TAGS to { tagNames() },
            "git.commit.signed" to { commit.rawGpgSignature != null },
            "git.commit.message.full" to { commit.fullMessage.removeSuffix("\n").removeSuffix("\r") },
            "git.commit.message.short" to { commit.shortMessage },
            "git.commit.time" to { Instant.ofEpochSecond(commit.commitTime.toLong()) },
            "git.commit.user.email" to { commit.authorIdent.emailAddress },
            "git.commit.user.name" to { commit.authorIdent.name },
        )
        internal val supportedKeys = fields.keys
    }
}

private class CommitMetadata(private val git: Git, val commit: RevCommit) {
    private fun readTags() = git.repository.refDatabase.getRefsByPrefix(Constants.R_TAGS)
    private val tags by lazy(LazyThreadSafetyMode.NONE) { readTags() }

    // JGit's describe command reads refs independently. Check names and targets
    // before accepting both properties as a single task input.
    fun tagsUnchanged(): Boolean = tags.isEmpty() ||
        tags.associate { it.name to it.objectId } == readTags().associate { it.name to it.objectId }

    fun describe(): String? {
        // Avoid walking the entire history when the checkout has no tags.
        if (tags.isEmpty()) return null
        return git.describe().setTarget(commit).setTags(true).call()
    }

    fun tagNames(): String? = tags.asSequence()
        .map { git.repository.refDatabase.peel(it) }
        .filter { (it.peeledObjectId ?: it.objectId) == commit.id }
        .map { it.name.removePrefix(Constants.R_TAGS) }
        .sorted()
        .joinToString(",")
        .ifEmpty { null }
}
