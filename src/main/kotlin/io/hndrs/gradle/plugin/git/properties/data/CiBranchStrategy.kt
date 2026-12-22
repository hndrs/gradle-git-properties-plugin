package io.hndrs.gradle.plugin.git.properties.data

internal typealias Environment = (String) -> String?

internal data class ResolvedBranch(val name: String, val source: String) {
    fun mapName(transform: (String) -> String) = copy(name = transform(name))
}

internal typealias BranchLookup = (String) -> ResolvedBranch?

internal interface CiBranchStrategy {
    val displayName: String
    val indicators: Set<String>
    fun resolve(env: BranchLookup): ResolvedBranch?
}

internal object GitLab : CiBranchStrategy {
    override val displayName = "GitLab CI"
    override val indicators = setOf("GITLAB_CI")
    override fun resolve(env: BranchLookup) =
        env("CI_MERGE_REQUEST_SOURCE_BRANCH_NAME") ?: env("CI_COMMIT_REF_NAME")
}

internal object GitHubActions : CiBranchStrategy {
    override val displayName = "GitHub Actions"
    override val indicators = setOf("GITHUB_ACTIONS")
    override fun resolve(env: BranchLookup) = env("GITHUB_HEAD_REF") ?: env("GITHUB_REF_NAME")
}

internal object GitHubFallback : CiBranchStrategy by GitHubActions {
    override val displayName = "Generic CI"
    override val indicators = setOf("CI")
}

internal object Travis : CiBranchStrategy {
    override val displayName = "Travis CI"
    override val indicators = setOf("TRAVIS")
    override fun resolve(env: BranchLookup) = env("TRAVIS_PULL_REQUEST_BRANCH") ?: env("TRAVIS_BRANCH")
}

internal object Jenkins : CiBranchStrategy {
    override val displayName = "Jenkins"
    override val indicators = setOf("JENKINS_URL", "JOB_NAME")
    override fun resolve(env: BranchLookup) =
        env("CHANGE_BRANCH") ?: env("BRANCH_NAME") ?: env("GIT_LOCAL_BRANCH")
            ?: env("GIT_BRANCH")?.mapName { it.removePrefix("refs/remotes/").removePrefix("origin/") }
}

internal object TeamCity : CiBranchStrategy {
    override val displayName = "TeamCity"
    override val indicators = setOf("TEAMCITY_VERSION")
    override fun resolve(env: BranchLookup) =
        (env("TEAMCITY_BUILD_BRANCH") ?: env("teamcity.build.branch"))?.takeUnless { it.name == "<default>" }
}

internal object Bamboo : CiBranchStrategy {
    override val displayName = "Bamboo"
    override val indicators = setOf("bamboo_buildKey", "BAMBOO_BUILDKEY")
    override fun resolve(env: BranchLookup) =
        env("bamboo_repository_pr_sourceBranch") ?: env("bamboo_planRepository_branch")
            ?: env("bamboo_planRepository_branchName") ?: env("BAMBOO_PLANREPOSITORY_BRANCH")
}

internal object CircleCI : CiBranchStrategy {
    override val displayName = "CircleCI"
    override val indicators = setOf("CIRCLECI")
    override fun resolve(env: BranchLookup) = env("CIRCLE_BRANCH") ?: env("CIRCLE_TAG")
}

internal object AzurePipelines : CiBranchStrategy {
    override val displayName = "Azure Pipelines"
    override val indicators = setOf("TF_BUILD")
    override fun resolve(env: BranchLookup) =
        (env("SYSTEM_PULLREQUEST_SOURCEBRANCH") ?: env("BUILD_SOURCEBRANCH"))?.mapName(String::shortRef)
}

internal object BitbucketPipelines : CiBranchStrategy {
    override val displayName = "Bitbucket Pipelines"
    override val indicators = setOf("BITBUCKET_BUILD_NUMBER")
    override fun resolve(env: BranchLookup) = env("BITBUCKET_BRANCH") ?: env("BITBUCKET_TAG")
}

internal object CodeBuild : CiBranchStrategy {
    override val displayName = "AWS CodeBuild"
    override val indicators = setOf("CODEBUILD_BUILD_ARN")

    override fun resolve(env: BranchLookup): ResolvedBranch? {
        env("CODEBUILD_WEBHOOK_HEAD_REF")?.let { return it.mapName(String::shortRef) }
        val trigger = env("CODEBUILD_WEBHOOK_TRIGGER")
        if (trigger != null && (trigger.name.startsWith("branch/") || trigger.name.startsWith("tag/"))) {
            return trigger.mapName { it.substringAfter('/') }
        }
        // A bare source version can also be a commit ID, PR number or S3 version.
        return env("CODEBUILD_SOURCE_VERSION")
            ?.takeIf { it.name.startsWith("refs/heads/") || it.name.startsWith("refs/tags/") }
            ?.mapName(String::shortRef)
    }
}

private fun String.shortRef(): String = when {
    startsWith("refs/heads/") -> removePrefix("refs/heads/")
    startsWith("refs/tags/") -> removePrefix("refs/tags/")
    else -> this
}
