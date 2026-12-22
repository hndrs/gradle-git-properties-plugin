package io.hndrs.gradle.plugin.git.properties

import io.kotest.matchers.string.shouldContain
import java.io.File
import java.util.zip.ZipFile

internal fun File.configureBoot(extra: String = "") {
    resolve("build.gradle").writeText("""
        plugins {
            id 'org.springframework.boot' version '4.2.1'
            id 'java'
            id 'io.hndrs.git-properties'
        }
        repositories { mavenCentral() }
        $extra
    """.trimIndent())
    val sources = resolve("src/main/java").apply { mkdirs() }
    sources.resolve("Main.java").writeText("public class Main { public static void main(String[] args) {} }")
}

internal fun File.assertJarCommit(path: String, commit: String) {
    ZipFile(resolve("build/libs/app.jar")).use { jar ->
        val entry = requireNotNull(jar.getEntry(path)) { "Missing $path in ${jar.name}" }
        jar.getInputStream(entry).bufferedReader().use { it.readText() } shouldContain "git.commit.id=$commit"
    }
}
