package io.hndrs.gradle.plugin.git.properties

import io.hndrs.gradle.plugin.git.properties.common.escapePropertyValue
import java.io.File

class PropertiesFileWriter(private val properties: Map<String, Any?>) {

    fun writeTo(file: File) {
        val fileContent = buildString {
            for ((key, value) in properties.toSortedMap()) {
                val text = value?.toString() ?: continue
                if (text.isNotBlank()) appendLine("$key=${text.escapePropertyValue()}")
            }
        }
        file.writeText(fileContent)
    }
}
