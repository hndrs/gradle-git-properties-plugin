package io.hndrs.gradle.plugin.git.properties

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.BasePlugin
import org.gradle.api.plugins.JavaPlugin
import org.gradle.language.jvm.tasks.ProcessResources

class GitPropertiesPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        val extension = target.extensions.create("gitProperties", GitPropertiesExtension::class.java)
        extension.includeInResources.convention(true)
        extension.commitIdAbbrevLength.convention(DEFAULT_COMMIT_ID_ABBREV_LENGTH)

        val generate = target.tasks.register("generateGitProperties", GenerateGitPropertiesTask::class.java) {
            group = BasePlugin.BUILD_GROUP
            commitIdAbbrevLength.convention(extension.commitIdAbbrevLength)
            includeKeys.convention(extension.includeKeys)
            excludeKeys.convention(extension.excludeKeys)
        }
        target.plugins.withType(JavaPlugin::class.java) {
            val output = generate.flatMap { it.output }
            target.tasks.named(JavaPlugin.PROCESS_RESOURCES_TASK_NAME, ProcessResources::class.java) {
                // An empty source removes both the task dependency and any previously copied file.
                from(extension.includeInResources.map { include ->
                    if (include) listOf(output) else emptyList()
                })
            }
        }
    }
}
