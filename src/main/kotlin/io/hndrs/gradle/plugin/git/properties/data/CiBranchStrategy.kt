package io.hndrs.gradle.plugin.git.properties.data

internal typealias Environment = (String) -> String?

internal interface CiBranchStrategy {
    val indicators: Set<String>
    fun resolve(env: Environment): String?
}

internal object GitLab : CiBranchStrategy {
    override val indicators = setOf("GITLAB_CI")
    override fun resolve(env: Environment) =
        env("CI_MERGE_REQUEST_SOURCE_BRANCH_NAME") ?: env("CI_COMMIT_REF_NAME")
}

internal object GitHubActions : CiBranchStrategy {
    override val indicators = setOf("GITHUB_ACTIONS")
    override fun resolve(env: Environment) = env("GITHUB_HEAD_REF") ?: env("GITHUB_REF_NAME")
}

internal object GitHubFallback : CiBranchStrategy by GitHubActions {
    override val indicators = setOf("CI")
}

internal object Travis : CiBranchStrategy {
    override val indicators = setOf("TRAVIS")
    override fun resolve(env: Environment) = env("TRAVIS_PULL_REQUEST_BRANCH") ?: env("TRAVIS_BRANCH")
}

internal object Jenkins : CiBranchStrategy {
    override val indicators = setOf("JENKINS_URL", "JOB_NAME")
    override fun resolve(env: Environment) =
        env("CHANGE_BRANCH") ?: env("BRANCH_NAME") ?: env("GIT_LOCAL_BRANCH")
            ?: env("GIT_BRANCH")?.removePrefix("refs/remotes/")?.removePrefix("origin/")
}

internal object TeamCity : CiBranchStrategy {
    override val indicators = setOf("TEAMCITY_VERSION")
    override fun resolve(env: Environment) =
        (env("TEAMCITY_BUILD_BRANCH") ?: env("teamcity.build.branch"))?.takeUnless { it == "<default>" }
}

internal object Bamboo : CiBranchStrategy {
    override val indicators = setOf("bamboo_buildKey", "BAMBOO_BUILDKEY")
    override fun resolve(env: Environment) =
        env("bamboo_repository_pr_sourceBranch") ?: env("bamboo_planRepository_branch")
            ?: env("bamboo_planRepository_branchName") ?: env("BAMBOO_PLANREPOSITORY_BRANCH")
}

internal object CircleCI : CiBranchStrategy {
    override val indicators = setOf("CIRCLECI")
    override fun resolve(env: Environment) = env("CIRCLE_BRANCH") ?: env("CIRCLE_TAG")
}

internal object AzurePipelines : CiBranchStrategy {
    override val indicators = setOf("TF_BUILD")
    override fun resolve(env: Environment) =
        (env("SYSTEM_PULLREQUEST_SOURCEBRANCH") ?: env("BUILD_SOURCEBRANCH"))?.shortRef()
}

internal object BitbucketPipelines : CiBranchStrategy {
    override val indicators = setOf("BITBUCKET_BUILD_NUMBER")
    override fun resolve(env: Environment) = env("BITBUCKET_BRANCH") ?: env("BITBUCKET_TAG")
}

internal object CodeBuild : CiBranchStrategy {
    override val indicators = setOf("CODEBUILD_BUILD_ARN")

    override fun resolve(env: Environment): String? {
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
}

private fun String.shortRef(): String = when {
    startsWith("refs/heads/") -> removePrefix("refs/heads/")
    startsWith("refs/tags/") -> removePrefix("refs/tags/")
    else -> this
}
