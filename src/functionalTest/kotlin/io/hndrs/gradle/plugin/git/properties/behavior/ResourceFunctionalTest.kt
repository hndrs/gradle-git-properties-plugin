package io.hndrs.gradle.plugin.git.properties.behavior

import io.hndrs.gradle.plugin.git.properties.GENERATED
import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.assertJarCommit
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.configureBoot
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.properties
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.file.shouldExist
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.SUCCESS

class ResourceFunctionalTest : StringSpec({
    "processResources includes a custom output and preserves other resources" {
        withProject {
            configure("""
                apply plugin: 'java'
                generateGitProperties.output.set(layout.buildDirectory.file('custom/git.properties'))
            """.trimIndent())
            val commit = initialCommit()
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
            initialCommit()
            val resources = resolve("src/main/resources").apply { mkdirs() }
            resources.resolve("git.properties").writeText("custom=true")
            runner("jar").buildAndFail().output shouldContain "git.properties"
        }
    }

    // Use the wrapper because Spring Boot 4 requires a newer Gradle than our minimum.
    if (System.getProperty("testGradleVersion") == null) {
        "bootJar packages the current commit under BOOT-INF/classes" {
            withProject {
                configureBoot()
                val commit = initialCommit()
                runner("bootJar").build()
                assertJarCommit("BOOT-INF/classes/git.properties", commit.name)
            }
        }
    }

    "the classes task generates and copies the main resource" {
        withProject {
            configure("apply plugin: 'java'")
            initialCommit()
            runner("classes").build().task(":$TASK")?.outcome shouldBe SUCCESS
            resolve(GENERATED).shouldExist()
            resolve("build/resources/main/git.properties").shouldExist()
        }
    }
})
