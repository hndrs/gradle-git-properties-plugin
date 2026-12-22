package io.hndrs.gradle.plugin.git.properties

import io.hndrs.gradle.plugin.git.properties.data.GitBranchPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitLogPropertiesProvider
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

@DisableCachingByDefault(because = "Prints a report to the console without writing files")
internal abstract class GitPropertiesReportTask : DefaultTask() {
    @get:Internal abstract val dotGitDirectory: DirectoryProperty
    @get:Internal abstract val branchName: Property<String>
    @get:Internal abstract val continueOnError: Property<Boolean>
    @get:Internal abstract val includeInResources: Property<Boolean>
    @get:Internal abstract val commitIdAbbrevLength: Property<Int>
    @get:Internal abstract val includeKeys: SetProperty<String>
    @get:Internal abstract val excludeKeys: SetProperty<String>

    @TaskAction
    fun report() {
        val length = validatedAbbrevLength(commitIdAbbrevLength.get())
        val included = includeKeys.get()
        val excluded = excludeKeys.get()
        val selected = selectedKeys(included, excluded)
        val configuredBranch = branchName.orNull
        val repository = readGit(dotGitDirectory.get().asFile, continueOnError.get()) { git ->
            val branch = GitBranchPropertiesProvider(git, configuredBranch).resolve()
            val keys = setOf("git.commit.id.abbrev", "git.closest.tag.name", "git.closest.tag.commit.count")
            val commit = GitLogPropertiesProvider(git, keys, length).get()
            buildString {
                row("Branch", branch.name)
                row("Source", branch.source)
                row("Commit", commit["git.commit.id.abbrev"])
                row("Closest tag", commit["git.closest.tag.name"] ?: "None")
                commit["git.closest.tag.commit.count"]?.let { row("Commits since tag", it) }
            }
        }

        logger.lifecycle(buildString {
            appendLine("Git properties")
            appendLine()
            appendLine("Repository")
            append(repository ?: "  Unavailable\n")
            appendLine()
            appendLine("Configuration")
            row("Include in resources", includeInResources.get())
            row("Continue on error", continueOnError.get())
            row("Abbreviation length", length)
            appendLine()
            appendLine("Properties")
            row("Selected", "${selected.size} of ${supportedKeys.size}")
            if (included.isNotEmpty()) row("Selected keys", selected.sorted().joinToString().ifEmpty { "None" })
            if (excluded.isNotEmpty()) row("Excluded", excluded.sorted().joinToString())
        }.trimEnd())
    }

    private fun StringBuilder.row(label: String, value: Any?) {
        appendLine("  ${label.padEnd(24)}$value")
    }
}
