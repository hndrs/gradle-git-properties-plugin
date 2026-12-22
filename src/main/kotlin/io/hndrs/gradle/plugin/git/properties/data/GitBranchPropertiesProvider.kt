package io.hndrs.gradle.plugin.git.properties.data

import org.eclipse.jgit.api.Git

internal class GitBranchPropertiesProvider(
    private val git: Git,
    private val branchName: String?,
    private val environment: Environment = System::getenv
) : GitPropertyProvider {

    override fun get(): Map<String, Any?> {
        val branch = branchName?.takeIf(String::isNotBlank)
            ?: CiBranchResolver().resolve(environment)
            ?: git.repository.branch
        return mapOf(GIT_BRANCH to branch)
    }

    companion object {
        const val GIT_BRANCH = "git.branch"
    }
}
