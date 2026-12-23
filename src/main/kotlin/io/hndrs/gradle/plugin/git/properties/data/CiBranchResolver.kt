package io.hndrs.gradle.plugin.git.properties.data

internal class CiBranchResolver(
    private val environment: Environment = SystemEnvironment,
    private val strategies: List<CiBranchStrategy> = defaultStrategies
) {
    fun resolve(): ResolvedBranch? {
        fun env(name: String) = environment[name]?.takeIf(String::isNotBlank)
        fun enabled(name: String): Boolean {
            val value = env(name) ?: return false
            return !value.equals("false", ignoreCase = true)
        }

        return strategies.firstNotNullOfOrNull { strategy ->
            if (strategy.indicators.none(::enabled)) return@firstNotNullOfOrNull null
            strategy.resolve { variable ->
                env(variable)?.let { ResolvedBranch(it, "${strategy.displayName} ($variable)") }
            }?.takeIf { it.name.isNotBlank() }
        }
    }

    private companion object {
        val defaultStrategies = listOf(
            GitLab, GitHubActions, Travis, Jenkins, TeamCity, Bamboo,
            CircleCI, AzurePipelines, BitbucketPipelines, CodeBuild,
            // Older builds may supply GitHub refs with only the generic CI flag.
            GitHubFallback
        )
    }
}
