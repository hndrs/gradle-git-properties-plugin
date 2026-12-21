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
        return selected.mapValues { (_, read) -> git.read(commit) }
    }

    companion object {
        private val fields = mapOf<String, Git.(RevCommit) -> Any?>(
            "git.commit.id" to { it.name },
            "git.commit.id.abbrev" to { it.name.substring(0, 7) },
            "git.commit.id.describe" to { describeCommit(it) },
            "git.commit.signed" to { it.rawGpgSignature != null },
            "git.commit.message.full" to { it.fullMessage.removeSuffix("\n").removeSuffix("\r") },
            "git.commit.message.short" to { it.shortMessage },
            "git.commit.time" to { Instant.ofEpochSecond(it.commitTime.toLong()) },
            "git.commit.user.email" to { it.authorIdent.emailAddress },
            "git.commit.user.name" to { it.authorIdent.name },
        )
        internal val supportedKeys = fields.keys
    }
}

private fun Git.describeCommit(commit: RevCommit): String? {
    // JGit walks the entire history even when there are no annotated tags.
    val refs = repository.refDatabase
    if (refs.getRefsByPrefix(Constants.R_TAGS).none { refs.peel(it).peeledObjectId != null }) return null
    return describe().setTarget(commit).call()
}
