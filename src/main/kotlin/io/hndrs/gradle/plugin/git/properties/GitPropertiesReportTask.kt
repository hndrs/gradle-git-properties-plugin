package io.hndrs.gradle.plugin.git.properties

import io.hndrs.gradle.plugin.git.properties.data.GitBranchPropertiesProvider.Companion.GIT_BRANCH
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

private val escapedCharacters = Regex("""[\\\p{Cc}\p{Zl}\p{Zp}]""")

@DisableCachingByDefault(because = "Prints a report to the console without writing files")
internal abstract class GitPropertiesReportTask : DefaultTask() {
    @get:Internal abstract val dotGitDirectory: DirectoryProperty
    @get:Input @get:Optional abstract val branchName: Property<String>
    @get:Input @get:Optional abstract val branchFromOption: Property<Boolean>
    @get:Input abstract val continueOnError: Property<Boolean>
    @get:Input abstract val includeInResources: Property<Boolean>
    @get:Input abstract val commitIdAbbrevLength: Property<Int>
    @get:Input abstract val includeKeys: SetProperty<String>
    @get:Input abstract val excludeKeys: SetProperty<String>

    @TaskAction
    fun report() {
        val selected = selectedKeys(includeKeys.get(), excludeKeys.get())
        logger.quiet(renderReport(readSnapshot(), selected))
    }

    private fun readSnapshot(): GitSnapshot? {
        val length = validatedAbbrevLength(commitIdAbbrevLength.get())
        val configuredBranch = branchName.orNull
        return readGit(dotGitDirectory.get().asFile, continueOnError.get()) { git ->
            collectMetadata(git, supportedKeys, length, configuredBranch, partial = true)
        }
    }

    private fun renderReport(snapshot: GitSnapshot?, selected: Set<String>) = buildString {
        appendLine("Git properties")
        appendLine()
        appendLine("Repository")
        if (snapshot == null) {
            appendLine("  Unavailable")
        } else {
            val source = if (branchFromOption.getOrElse(false)) {
                "--branch-name"
            } else snapshot.branchSource ?: "[unavailable]"
            row("Branch", snapshot.displayValue(GIT_BRANCH))
            row("Source", source)
            row("Commit", snapshot.displayValue("git.commit.id.abbrev"))
            row("Closest tag", snapshot.displayValue("git.closest.tag.name", "None"))
            snapshot.values["git.closest.tag.commit.count"]?.let { row("Commits since tag", it) }
        }
        appendLine()
        appendLine("Configuration")
        row("Include in resources", includeInResources.get())
        row("Continue on error", continueOnError.get())
        row("Abbreviation length", commitIdAbbrevLength.get())
        appendLine()
        appendLine("Properties")
        row("Selected", "${selected.size} of ${supportedKeys.size}")
        appendLine()
        propertyRow("Property", "Status", "Value")
        for (key in supportedKeys.sorted()) {
            val status = if (key in selected) "included" else "excluded"
            propertyRow(key, status, snapshot?.displayValue(key) ?: "[unavailable]")
        }
    }.trimEnd()

    private fun GitSnapshot.displayValue(key: String, missing: String = "[missing]"): String {
        if (key !in values) return "[unavailable]"
        return when (val value = values[key]) {
            null -> missing
            is List<*> -> value.joinToString(",")
            else -> value.toString().ifBlank { missing }
        }
    }

    private fun StringBuilder.row(label: String, value: Any) {
        appendLine("  ${label.padEnd(24)}${value.toString().singleLine()}")
    }

    private fun StringBuilder.propertyRow(key: String, status: String, value: String) {
        appendLine("  ${key.padEnd(30)}${status.padEnd(12)}${value.singleLine()}")
    }

    private fun String.singleLine() = replace(escapedCharacters) {
        when (it.value) {
            "\\" -> "\\\\"
            "\n" -> "\\n"
            "\r" -> "\\r"
            "\t" -> "\\t"
            else -> "\\u%04x".format(it.value.single().code)
        }
    }
}
