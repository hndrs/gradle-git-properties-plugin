package io.hndrs.gradle.plugin.git.properties.data

import org.eclipse.jgit.api.Git
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters

class GitBranchPropertiesProvider(
    private val git: Git,
    private val branchName: String?
) : GitPropertyProvider {

    override fun get(): Map<String, Any?> =
        mapOf(GIT_BRANCH to (branchName ?: resolveBranchName() ?: git.repository.branch))

    // Gradle evaluates this when checking task inputs, including on configuration cache hits.
    internal abstract class CiBranch : ValueSource<String, ValueSourceParameters.None> {
        override fun obtain(): String? = resolveBranchName()
    }

    /**
     * Wrapper object for mocking
     */
    object EnvProvider {
        fun getEnv(name: String): String? = System.getenv(name)
    }

    companion object {
        private fun resolveBranchName(): String? {
            return CI_ENV_BRANCH_MAPPING.entries.firstNotNullOfOrNull { (ci, variables) ->
                if (EnvProvider.getEnv(ci).isNullOrBlank()) return@firstNotNullOfOrNull null
                variables.firstNotNullOfOrNull { EnvProvider.getEnv(it)?.takeIf(String::isNotBlank) }
            }
        }

        private const val GIT_BRANCH = "git.branch"
        private val CI_ENV_BRANCH_MAPPING = mapOf(
            "GITLAB_CI" to arrayOf("CI_COMMIT_REF_NAME"),
            "CI" to arrayOf("GITHUB_HEAD_REF", "GITHUB_REF_NAME"),
            "TRAVIS" to arrayOf("TRAVIS_BRANCH")
        )
    }
}
