package io.hndrs.gradle.plugin.git.properties.data

import org.eclipse.jgit.api.Git

class GitBranchPropertiesProvider(
    private val git: Git,
    private val branchName: String?
) : GitPropertyProvider {

    override fun get(): Map<String, Any?> =
        mapOf(GIT_BRANCH to (branchName?.takeIf(String::isNotBlank) ?: resolveBranchName() ?: git.repository.branch))

    /**
     * Wrapper object for mocking
     */
    object EnvProvider {
        fun getEnv(name: String): String? = System.getenv(name)
    }

    companion object {
        private fun resolveBranchName(): String? {
            return CI_ENV_BRANCH_MAPPING.entries.firstNotNullOfOrNull { (ci, variables) ->
                val enabled = EnvProvider.getEnv(ci)
                if (enabled.isNullOrBlank() || enabled.equals("false", ignoreCase = true)) {
                    return@firstNotNullOfOrNull null
                }
                variables.firstNotNullOfOrNull { EnvProvider.getEnv(it)?.takeIf(String::isNotBlank) }
            }
        }

        internal const val GIT_BRANCH = "git.branch"
        private val CI_ENV_BRANCH_MAPPING = mapOf(
            "GITLAB_CI" to arrayOf("CI_COMMIT_REF_NAME"),
            "GITHUB_ACTIONS" to arrayOf("GITHUB_HEAD_REF", "GITHUB_REF_NAME"),
            "CI" to arrayOf("GITHUB_HEAD_REF", "GITHUB_REF_NAME"),
            "TRAVIS" to arrayOf("TRAVIS_BRANCH")
        )
    }
}
