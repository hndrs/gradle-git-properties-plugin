package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.eclipse.jgit.api.Git
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE
import java.io.File
import kotlin.io.path.createTempDirectory

class PublishedPluginTest : StringSpec({
    for (kotlin in listOf(true, false)) {
        "resolves the published marker in a ${if (kotlin) "Kotlin" else "Groovy"} DSL build" {
            val root = createTempDirectory("git-consumer-").toFile()
            try {
                val repo = File(System.getProperty("pluginRepository")).toURI()
                val version = System.getProperty("pluginVersion")
                root.resolve("settings.gradle").writeText("""
                    pluginManagement {
                        repositories {
                            maven { url = uri('$repo') }
                            mavenCentral()
                        }
                    }
                    rootProject.name = 'consumer'
                """.trimIndent())
                val resources = root.resolve("src/main/resources").apply { mkdirs() }
                resources.resolve("app.txt").writeText("app")
                val build = root.resolve(if (kotlin) "build.gradle.kts" else "build.gradle")
                build.writeText("""
                    plugins {
                        id("java")
                        id("io.hndrs.git-properties") version "$version"
                    }
                """.trimIndent())
                val commit = Git.init().setDirectory(root).call().use {
                    it.commit().setAuthor("Test", "test@example.org").setCommitter("Test", "test@example.org")
                        .setMessage("First").setAllowEmpty(true).setSign(false).call()
                }

                // Resolve the plugin marker and its runtime dependencies without TestKit classpath injection.
                val ci = System.getenv() + ("GITLAB_CI" to "true")
                val runner = GradleRunner.create().withProjectDir(root)
                    .withEnvironment(ci + ("CI_COMMIT_REF_NAME" to "main"))
                    .apply { System.getProperty("testGradleVersion")?.let { withGradleVersion(it) } }
                    .withArguments("classes", "--configuration-cache", "--configuration-cache-problems=fail",
                        "-Dorg.gradle.unsafe.isolated-projects=true", "--stacktrace")
                runner.build()
                val second = runner.build()
                second.output shouldContain "Configuration cache entry reused"
                second.task(":generateGitProperties")?.outcome shouldBe UP_TO_DATE
                val output = root.resolve("build/resources/main/git.properties")
                output.readLines() shouldContain "git.commit.id=${commit.name}"
                output.readLines() shouldContain "git.commit.id.abbrev=${commit.name.take(7)}"
                output.readLines() shouldContain "git.branch=main"

                val changed = runner.withEnvironment(ci + ("CI_COMMIT_REF_NAME" to "feature")).build()
                changed.output shouldContain "Configuration cache entry reused"
                changed.task(":generateGitProperties")?.outcome shouldBe SUCCESS
                output.readLines() shouldContain "git.branch=feature"

                build.appendText("\n" + """
                    gitProperties {
                        dotGitDirectory.set(layout.projectDirectory.dir(".git"))
                        commitIdAbbrevLength.set(12)
                        includeKeys.addAll("git.branch", "git.commit.id", "git.commit.id.abbrev", "git.build.host")
                        excludeKeys.add("git.build.host")
                    }
                """.trimIndent())
                runner.build()
                output.readLines() shouldBe listOf(
                    "git.branch=feature", "git.commit.id=${commit.name}", "git.commit.id.abbrev=${commit.name.take(12)}"
                )

                build.appendText("\ngitProperties { includeInResources.set(false) }\n")
                runner.build().task(":generateGitProperties") shouldBe null
                output.exists() shouldBe false
                output.resolveSibling("app.txt").readText() shouldBe "app"
            } finally {
                root.deleteRecursively()
            }
        }
    }
})
