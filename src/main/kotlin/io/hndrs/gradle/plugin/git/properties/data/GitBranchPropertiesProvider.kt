package io.hndrs.gradle.plugin.git.properties.data

import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.Repository

internal class GitBranchPropertiesProvider(
    private val git: Git,
    private val branchName: String?,
    private val ciBranchResolver: CiBranchResolver = CiBranchResolver()
) : GitPropertyProvider {

    val resolved: ResolvedBranch by lazy(LazyThreadSafetyMode.NONE) { resolve() }

    override fun get(): Map<String, Any?> = mapOf(GIT_BRANCH to resolved.name)

    private fun resolve(): ResolvedBranch {
        branchName?.takeIf(String::isNotBlank)?.let { return ResolvedBranch(it, "Configured branch") }
        ciBranchResolver.resolve()?.let { return it }
        val head = git.repository.fullBranch
        return if (ObjectId.isId(head)) ResolvedBranch(head, "Detached HEAD")
        else ResolvedBranch(Repository.shortenRefName(head), "Local Git branch")
    }

    companion object {
        const val GIT_BRANCH = "git.branch"
    }
}
