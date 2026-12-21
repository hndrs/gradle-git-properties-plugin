package io.hndrs.gradle.plugin.git.properties.data

import org.eclipse.jgit.api.Git

class GitBranchPropertiesProvider(
    private val git: Git,
    private val branchName: String?
) : GitPropertyProvider {

    override fun get(): Map<String, Any?> {
        val branch = branchName?.takeIf(String::isNotBlank)
            ?: CiBranchResolver().resolve(EnvProvider::getEnv)
            ?: git.repository.branch
        return mapOf(GIT_BRANCH to branch)
    }

    /**
     * Wrapper object for mocking
     */
    object EnvProvider {
        fun getEnv(name: String): String? = System.getenv(name)
    }

    companion object {
        internal const val GIT_BRANCH = "git.branch"
    }
}
