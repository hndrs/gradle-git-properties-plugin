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
        internal const val GIT_BRANCH = "git.branch"

        private val sources = listOf(
            "GITLAB_CI" to { env("CI_COMMIT_REF_NAME") },
            "GITHUB_ACTIONS" to ::github,
            "TRAVIS" to { env("TRAVIS_BRANCH") },
            "JENKINS_URL" to ::jenkins,
            "JOB_NAME" to ::jenkins,
            "TEAMCITY_VERSION" to ::teamCity,
            "bamboo_buildKey" to ::bamboo,
            "BAMBOO_BUILDKEY" to ::bamboo,
            "CIRCLECI" to { env("CIRCLE_BRANCH", "CIRCLE_TAG") },
            "TF_BUILD" to { env("SYSTEM_PULLREQUEST_SOURCEBRANCH", "BUILD_SOURCEBRANCH")?.shortRef() },
            "BITBUCKET_BUILD_NUMBER" to { env("BITBUCKET_BRANCH", "BITBUCKET_TAG") },
            "CODEBUILD_BUILD_ARN" to ::codeBuild,
            // Older builds may supply GitHub refs with only the generic CI flag.
            "CI" to ::github
        )

        private fun resolveBranchName(): String? = sources.firstNotNullOfOrNull { (marker, read) ->
            val enabled = env(marker)
            if (enabled == null || enabled.equals("false", ignoreCase = true)) null
            else read()?.takeIf(String::isNotBlank)
        }

        private fun env(vararg names: String): String? =
            names.firstNotNullOfOrNull { EnvProvider.getEnv(it)?.takeIf(String::isNotBlank) }

        private fun github() = env("GITHUB_HEAD_REF", "GITHUB_REF_NAME")

        private fun jenkins() = env("CHANGE_BRANCH", "BRANCH_NAME", "GIT_LOCAL_BRANCH")
            ?: env("GIT_BRANCH")?.removePrefix("refs/remotes/")?.removePrefix("origin/")

        private fun teamCity() = env("TEAMCITY_BUILD_BRANCH", "teamcity.build.branch")
            ?.takeUnless { it == "<default>" }

        private fun bamboo() = env(
            "bamboo_repository_pr_sourceBranch", "bamboo_planRepository_branch",
            "bamboo_planRepository_branchName", "BAMBOO_PLANREPOSITORY_BRANCH"
        )

        private fun codeBuild(): String? {
            env("CODEBUILD_WEBHOOK_HEAD_REF")?.let { return it.shortRef() }
            val trigger = env("CODEBUILD_WEBHOOK_TRIGGER")
            if (trigger != null && (trigger.startsWith("branch/") || trigger.startsWith("tag/"))) {
                return trigger.substringAfter('/')
            }
            // A bare source version can also be a commit ID, PR number or S3 version.
            return env("CODEBUILD_SOURCE_VERSION")
                ?.takeIf { it.startsWith("refs/heads/") || it.startsWith("refs/tags/") }
                ?.shortRef()
        }

        private fun String.shortRef(): String = when {
            startsWith("refs/heads/") -> removePrefix("refs/heads/")
            startsWith("refs/tags/") -> removePrefix("refs/tags/")
            else -> this
        }
    }
}
