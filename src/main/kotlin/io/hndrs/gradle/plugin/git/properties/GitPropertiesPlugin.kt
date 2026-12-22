package io.hndrs.gradle.plugin.git.properties

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.BasePlugin
import org.gradle.api.plugins.JavaPlugin
import org.gradle.language.jvm.tasks.ProcessResources

class GitPropertiesPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        val extension = target.extensions.create("gitProperties", GitPropertiesExtension::class.java)
        extension.dotGitDirectory.convention(target.isolated.rootProject.projectDirectory.dir(".git"))
        extension.output.convention(target.layout.buildDirectory.file("generated/resources/git/git.properties"))
        extension.continueOnError.convention(false)
        extension.includeInResources.convention(true)
        extension.commitIdAbbrevLength.convention(DEFAULT_COMMIT_ID_ABBREV_LENGTH)

        val generate = target.tasks.register("generateGitProperties", GenerateGitPropertiesTask::class.java) {
            group = BasePlugin.BUILD_GROUP
            dotGitDirectory.set(extension.dotGitDirectory)
            output.set(extension.output)
            branchName.set(extension.branchName)
            continueOnError.set(extension.continueOnError)
            commitIdAbbrevLength.set(extension.commitIdAbbrevLength)
            includeKeys.set(extension.includeKeys)
            excludeKeys.set(extension.excludeKeys)
        }
        target.tasks.register("gitPropertiesReport", GitPropertiesReportTask::class.java) {
            group = "help"
            description = "Displays Git metadata, branch detection and property selection."
            // Link settings only. Reporting must never schedule generation or consume its output.
            val generation = generate.get()
            dotGitDirectory.set(generation.dotGitDirectory)
            branchName.set(generation.branchName)
            branchFromOption.set(generation.branchFromOption)
            extensionBranch.set(extension.branchName)
            continueOnError.set(generation.continueOnError)
            includeInResources.set(extension.includeInResources)
            commitIdAbbrevLength.set(generation.commitIdAbbrevLength)
            includeKeys.set(generation.includeKeys)
            excludeKeys.set(generation.excludeKeys)
        }
        target.plugins.withType(JavaPlugin::class.java) {
            val output = generate.flatMap { it.output }
            val include = extension.includeInResources
            // Cache the source selection with the task graph so they cannot disagree on reuse.
            val resources = target.providers.provider {
                if (include.get()) listOf(output) else emptyList()
            }
            target.tasks.named(JavaPlugin.PROCESS_RESOURCES_TASK_NAME, ProcessResources::class.java) {
                from(resources)
            }
        }
    }
}
