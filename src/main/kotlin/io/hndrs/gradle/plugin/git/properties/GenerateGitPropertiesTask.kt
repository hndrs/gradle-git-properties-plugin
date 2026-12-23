package io.hndrs.gradle.plugin.git.properties

import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import java.nio.file.Files

@CacheableTask
internal abstract class GenerateGitPropertiesTask : DefaultTask() {
    @get:Input
    @get:Optional
    abstract val contents: Property<String>

    @get:OutputFile
    abstract val output: RegularFileProperty

    @TaskAction
    fun generateGitProperties() {
        val file = output.get().asFile
        val text = contents.orNull
        if (text == null) {
            Files.deleteIfExists(file.toPath())
        } else {
            file.writeText(text)
        }
    }
}
