package io.hndrs.gradle.plugin.git.properties.data

import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.Repository

internal class GitBranchPropertiesProvider(
    private val git: Git,
    private val branchName: String?,
    private val ciBranchResolver: CiBranchResolver = CiBranchResolver()
) : GitPropertyProvider {

    var source: String? = null
        private set

    override fun get(): Map<String, Any?> {
        val branch = resolve()
        source = branch.source
        return mapOf(GIT_BRANCH to branch.name)
    }

    private fun resolve(): ResolvedBranch {
        branchName?.takeIf(String::isNotBlank)?.let { return ResolvedBranch(it, "gitProperties.branchName") }
        ciBranchResolver.resolve()?.let { return it }
        val head = git.repository.fullBranch
        return if (ObjectId.isId(head)) ResolvedBranch(head, "Detached HEAD")
        else ResolvedBranch(Repository.shortenRefName(head), "Local Git branch")
    }

    companion object {
        const val GIT_BRANCH = "git.branch"
    }
}
