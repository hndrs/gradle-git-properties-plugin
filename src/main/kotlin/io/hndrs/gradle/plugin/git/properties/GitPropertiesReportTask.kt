package io.hndrs.gradle.plugin.git.properties

import io.hndrs.gradle.plugin.git.properties.data.BuildHostPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitBranchPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitConfigPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.GitLogPropertiesProvider
import io.hndrs.gradle.plugin.git.properties.data.ResolvedBranch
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
        val selected = selectedKeys(includeKeys.get(), excludeKeys.get())
        val configuredBranch = branchName.orNull
        val repository = readGit(dotGitDirectory.get().asFile, continueOnError.get()) { git ->
            val branch = GitBranchPropertiesProvider(git, configuredBranch).resolve()
            val values = GitLogPropertiesProvider(git, supportedKeys, length).get() +
                GitConfigPropertiesProvider(git, supportedKeys).get() + BuildHostPropertiesProvider().get() +
                (GitBranchPropertiesProvider.GIT_BRANCH to branch.name)
            Snapshot(branch, values)
        }

        logger.lifecycle(buildString {
            appendLine("Git properties")
            appendLine()
            appendLine("Repository")
            if (repository == null) {
                appendLine("  Unavailable")
            } else {
                row("Branch", repository.branch.name)
                row("Source", repository.branch.source)
                row("Commit", repository.values["git.commit.id.abbrev"])
                row("Closest tag", repository.values["git.closest.tag.name"] ?: "None")
                repository.values["git.closest.tag.commit.count"]?.let { row("Commits since tag", it) }
            }
            appendLine()
            appendLine("Configuration")
            row("Include in resources", includeInResources.get())
            row("Continue on error", continueOnError.get())
            row("Abbreviation length", length)
            appendLine()
            appendLine("Properties")
            row("Selected", "${selected.size} of ${supportedKeys.size}")
            appendLine()
            for (key in supportedKeys.sorted()) {
                val value = repository?.displayValue(key) ?: "[unavailable]"
                val status = if (key in selected) "" else " [excluded]"
                row(key, value + status, width = 30)
            }
        }.trimEnd())
    }

    private class Snapshot(val branch: ResolvedBranch, val values: Map<String, Any?>) {
        fun displayValue(key: String): String = when (val value = values[key]) {
            null -> "[missing]"
            is List<*> -> value.joinToString(",")
            else -> value.toString().ifBlank { "[missing]" }
        }
    }

    private fun StringBuilder.row(label: String, value: Any?, width: Int = 24) {
        // Keep multi-line commit messages and terminal control characters on one report line.
        val text = value.toString().replace(Regex("""[\p{Cc}\p{Zl}\p{Zp}]""")) {
            when (it.value) {
                "\n" -> "\\n"
                "\r" -> "\\r"
                "\t" -> "\\t"
                else -> "\\u%04x".format(it.value.single().code)
            }
        }
        appendLine("  ${label.padEnd(width)}$text")
    }
}
