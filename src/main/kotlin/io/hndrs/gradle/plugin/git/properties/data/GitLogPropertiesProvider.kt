package io.hndrs.gradle.plugin.git.properties.data

import io.hndrs.gradle.plugin.git.properties.DEFAULT_COMMIT_ID_ABBREV_LENGTH
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.revwalk.RevCommit
import java.time.Instant

class GitLogPropertiesProvider internal constructor(
    private val git: Git,
    private val keys: Set<String>,
    private val abbrevLength: Int = DEFAULT_COMMIT_ID_ABBREV_LENGTH,
    private val tagMatch: Set<String> = emptySet()
) : GitPropertyProvider {

    constructor(git: Git) : this(git, supportedKeys)

    override fun get(): Map<String, Any?> {
        val selected = fields.filterKeys { it in keys }
        if (selected.isEmpty()) return emptyMap()
        val commit = git.log().setMaxCount(1).call().firstOrNull() ?: return emptyMap()
        val metadata = CommitMetadata(git, commit, abbrevLength, tagMatch)
        return selected.mapValues { (_, read) -> metadata.read() }
    }

    companion object {
        private val fields = mapOf<String, CommitMetadata.() -> Any?>(
            "git.commit.id" to { commit.name },
            "git.commit.id.abbrev" to { commit.name.take(abbrevLength) },
            "git.commit.id.describe" to { description?.displayName },
            "git.closest.tag.name" to { description?.tag },
            "git.closest.tag.commit.count" to { description?.commitCount },
            "git.tags" to { tagNames() },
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

private class CommitMetadata(
    private val git: Git,
    val commit: RevCommit,
    val abbrevLength: Int,
    tagMatch: Set<String>
) {
    private val tags by lazy(LazyThreadSafetyMode.NONE) {
        git.repository.refDatabase.getRefsByPrefix(Constants.R_TAGS)
    }

    val description by lazy(LazyThreadSafetyMode.NONE) {
        // Avoid walking the entire history when the checkout has no tags.
        if (tags.isEmpty()) return@lazy null
        val command = git.describe().setTarget(commit).setTags(true).setLong(true)
        if (tagMatch.isNotEmpty()) command.setMatch(*tagMatch.toTypedArray())
        command.call()?.let(::TagDescription)
    }

    fun tagNames(): List<String>? = tags.asSequence()
        .map { git.repository.refDatabase.peel(it) }
        .filter { (it.peeledObjectId ?: it.objectId) == commit.id }
        .map { it.name.removePrefix(Constants.R_TAGS) }
        .sorted()
        .toList()
        .ifEmpty { null }
}

private class TagDescription(longDescription: String) {
    // JGit appends -<count>-g<hash> even on exact matches. The tag itself may contain hyphens.
    private val tagAndCount = longDescription.substringBeforeLast("-g")
    val tag = tagAndCount.substringBeforeLast('-')
    val commitCount = tagAndCount.substringAfterLast('-').toInt()
    val displayName = if (commitCount == 0) tag else longDescription
}
