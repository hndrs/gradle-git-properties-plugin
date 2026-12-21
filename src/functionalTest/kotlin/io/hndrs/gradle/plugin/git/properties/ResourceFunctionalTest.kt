package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE
import java.io.File
import java.util.zip.ZipFile

class ResourceFunctionalTest : StringSpec({
    "processResources includes a custom output and preserves other resources" {
        withProject {
            configure("""
                apply plugin: 'java'
                generateGitProperties.output.set(layout.buildDirectory.file('custom/git.properties'))
            """.trimIndent())
            val commit = repository().use { it.commitChange() }
            val resources = resolve("src/main/resources").apply { mkdirs() }
            resources.resolve("app.txt").writeText("app")
            val result = runner("processResources").build()
            result.task(":$TASK")?.outcome shouldBe SUCCESS
            properties("build/resources/main/git.properties")["git.commit.id"] shouldBe commit.name
            resolve("build/resources/main/app.txt").readText() shouldBe "app"
        }
    }

    "a duplicate git.properties fails instead of silently overwriting one of the files" {
        withProject {
            configure("apply plugin: 'java'")
            repository().use { it.commitChange() }
            val resources = resolve("src/main/resources").apply { mkdirs() }
            resources.resolve("git.properties").writeText("custom=true")
            runner("jar").buildAndFail().output shouldContain "git.properties"
        }
    }

    "opting out keeps generation available without requiring Git to run tests" {
        withProject {
            configure("""
                apply plugin: 'java'
                gitProperties { includeInResources.set(false) }
            """.trimIndent())
            runner("test").build().task(":$TASK") shouldBe null

            val commit = repository().use { it.commitChange() }
            runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
            properties()["git.commit.id"] shouldBe commit.name

            val result = runner("test").build()
            result.output shouldContain "Configuration cache entry reused"
            result.task(":$TASK") shouldBe null
            resolve("build/resources/main/git.properties").exists() shouldBe false
        }
    }

    // Use the wrapper because Spring Boot 4 requires a newer Gradle than our minimum.
    if (System.getProperty("testGradleVersion") == null) {
        "bootJar packages the current commit under BOOT-INF/classes" {
            withProject {
                configureBoot()
                val commit = repository().use { it.commitChange() }
                runner("bootJar").build()
                assertBootJarCommit(commit.name)
            }
        }

        "bootJar alone can request metadata without putting it on the test classpath" {
            withProject {
                configureBoot("""
                    gitProperties { includeInResources.set(false) }
                    tasks.named('bootJar') {
                        from(tasks.named('generateGitProperties')) { into 'BOOT-INF/classes' }
                    }
                """.trimIndent())
                repository().use { git ->
                    git.commitChange()
                    runner("test").build().task(":$TASK") shouldBe null
                    runner("test", "bootJar").build()
                    val next = git.commitChange()
                    val result = runner("test", "bootJar").build()
                    result.output shouldContain "Configuration cache entry reused"
                    result.task(":$TASK")?.outcome shouldBe SUCCESS
                    resolve("build/resources/main/git.properties").exists() shouldBe false
                    assertBootJarCommit(next.name)
                }
            }
        }
    }

    for (normalize in listOf(false, true)) {
        "a new commit updates the jar with runtime classpath normalization set to $normalize" {
            withProject {
                configure("""
                    apply plugin: 'java'
                    if ($normalize) {
                        normalization { runtimeClasspath { ignore('git.properties') } }
                    }
                    tasks.register('consume') {
                        inputs.files(sourceSets.main.runtimeClasspath).withNormalizer(ClasspathNormalizer)
                        outputs.file(layout.buildDirectory.file('marker'))
                        doLast { outputs.files.singleFile.text = 'done' }
                    }
                """.trimIndent())
                repository().use { git ->
                    git.commitChange()
                    runner("consume", "jar").build()
                    val next = git.commitChange()
                    val result = runner("consume", "jar").build()
                    result.output shouldContain "Configuration cache entry reused"
                    result.task(":consume")?.outcome shouldBe if (normalize) UP_TO_DATE else SUCCESS
                    ZipFile(resolve("build/libs/app.jar")).use { jar ->
                        val entry = jar.getEntry("git.properties")
                        jar.getInputStream(entry).bufferedReader().use { it.readText() } shouldContain
                            "git.commit.id=${next.name}"
                    }
                }
            }
        }
    }
})

private fun File.configureBoot(extra: String = "") {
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

private fun File.assertBootJarCommit(commit: String) {
    ZipFile(resolve("build/libs/app.jar")).use { jar ->
        val entry = jar.getEntry("BOOT-INF/classes/git.properties")
        jar.getInputStream(entry).bufferedReader().use { it.readText() } shouldContain "git.commit.id=$commit"
    }
}
