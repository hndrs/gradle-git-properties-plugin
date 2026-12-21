package io.hndrs.gradle.plugin.git.properties

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.BasePlugin
import org.gradle.api.plugins.JavaPlugin
import org.gradle.language.jvm.tasks.ProcessResources

class GitPropertiesPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        val generate = target.tasks.register("generateGitProperties", GenerateGitPropertiesTask::class.java) {
            group = BasePlugin.BUILD_GROUP
        }
        target.plugins.withType(JavaPlugin::class.java) {
            target.tasks.named(JavaPlugin.PROCESS_RESOURCES_TASK_NAME, ProcessResources::class.java) {
                from(generate)
            }
        }
    }
}
