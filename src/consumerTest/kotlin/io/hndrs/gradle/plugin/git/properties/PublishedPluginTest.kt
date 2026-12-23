package io.hndrs.gradle.plugin.git.properties

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.file.shouldNotExist
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.eclipse.jgit.api.Git
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE
import java.io.File

class PublishedPluginTest : StringSpec({
    "Kotlin DSL exposes the task type and allows independent generation" {
        val root = tempdir()
        val commit = root.prepareConsumer("build.gradle.kts")
        root.resolve("build.gradle.kts").appendText("\n" + """
            gitProperties {
                includeKeys.addAll("git.branch", "git.commit.id.abbrev")
                branchName.set("release")
                commitIdAbbrevLength.set(12)
            }
            tasks.register<io.hndrs.gradle.plugin.git.properties.GenerateGitPropertiesTask>("extraGit") {
                dotGitDirectory.set(layout.projectDirectory.dir(".git"))
                branchName.set("other")
                includeKeys.add("git.branch")
                output.set(layout.buildDirectory.file("extra/git.properties"))
            }
        """.trimIndent())

        root.consumerRunner().withTestBuildArguments("classes", "extraGit").build()

        root.resolve("build/extra/git.properties").readLines() shouldBe listOf("git.branch=other")
        root.resolve("build/resources/main/git.properties").readLines() shouldBe listOf(
            "git.branch=release", "git.commit.id.abbrev=${commit.take(12)}"
        )
    }

    for ((dsl, script) in mapOf("Kotlin" to "build.gradle.kts", "Groovy" to "build.gradle")) {
        "$dsl DSL uses metadata in an archive name without generating git.properties" {
            val root = tempdir()
            val commit = root.prepareConsumer(script)
            root.resolve(script).appendText("\n" + """
                gitProperties {
                    includeInResources.set(false)
                    excludeKeys.add("git.commit.id.abbrev")
                    commitIdAbbrevLength.set(12)
                }
                tasks.jar {
                    archiveClassifier.set(gitProperties.metadata.commit.idAbbrev)
                }
            """.trimIndent())

            val runner = root.consumerRunner().withTestBuildArguments("jar")
            runner.build()
            val result = runner.build()
            assertSoftly {
                result.output shouldContain "Configuration cache entry reused"
                result.task(":generateGitProperties") shouldBe null
                root.resolve("build/libs/consumer-${commit.take(12)}.jar").isFile shouldBe true
            }
        }

        "$dsl DSL resolves the published plugin and tracks branch changes on configuration cache reuse" {
            val root = tempdir()
            val commit = root.prepareConsumer(script)
            val runner = root.consumerRunner()
            val output = root.resolve("build/resources/main/git.properties")
            val ci = System.getenv() - "CI_MERGE_REQUEST_SOURCE_BRANCH_NAME" + ("GITLAB_CI" to "true")

            runner.withEnvironment(ci + ("CI_COMMIT_REF_NAME" to "main")).build()
            assertSoftly(runner.build()) {
                this.output shouldContain "Configuration cache entry reused"
                task(":generateGitProperties")?.outcome shouldBe UP_TO_DATE
            }
            assertSoftly(output.readLines()) {
                this shouldContain "git.commit.id=$commit"
                this shouldContain "git.commit.id.abbrev=${commit.take(7)}"
                this shouldContain "git.branch=main"
            }

            val mergeRequest = ci + mapOf(
                "CI_COMMIT_REF_NAME" to "main", "CI_MERGE_REQUEST_SOURCE_BRANCH_NAME" to "feature"
            )
            val changed = runner.withEnvironment(mergeRequest).build()
            assertSoftly(changed) {
                this.output shouldContain "Configuration cache entry reused"
                task(":generateGitProperties")?.outcome shouldBe SUCCESS
            }
            output.readLines() shouldContain "git.branch=feature"
        }

        "$dsl DSL configures the published extension and can remove a previously generated resource" {
            val root = tempdir()
            val commit = root.prepareConsumer(script)
            val build = root.resolve(script)
            val output = root.resolve("build/resources/main/git.properties")
            val runner = root.consumerRunner().withEnvironment(
                System.getenv() + mapOf("GITLAB_CI" to "true", "CI_COMMIT_REF_NAME" to "feature")
            )

            build.appendText("\n" + """
                gitProperties {
                    dotGitDirectory.set(layout.projectDirectory.dir(".git"))
                    output.set(layout.buildDirectory.file("custom/git.properties"))
                    continueOnError.set(false)
                    branchName.set("release")
                    commitIdAbbrevLength.set(12)
                    includeKeys.addAll("git.branch", "git.commit.id", "git.commit.id.abbrev", "git.build.host")
                    excludeKeys.add("git.build.host")
                }
            """.trimIndent())
            runner.build()
            val expected = listOf(
                "git.branch=release", "git.commit.id=$commit", "git.commit.id.abbrev=${commit.take(12)}"
            )
            assertSoftly {
                root.resolve("build/custom/git.properties").readLines() shouldBe expected
                output.readLines() shouldBe expected
            }

            build.appendText("\ngitProperties { includeInResources.set(false) }\n")
            runner.build().task(":generateGitProperties") shouldBe null
            output.shouldNotExist()
            output.resolveSibling("app.txt").readText() shouldBe "app"
        }
    }
})

private fun File.prepareConsumer(script: String): String {
    val repo = File(System.getProperty("pluginRepository")).toURI()
    val version = System.getProperty("pluginVersion")
    resolve("settings.gradle").writeText("""
        pluginManagement {
            repositories {
                maven { url = uri('$repo') }
                mavenCentral()
            }
        }
        rootProject.name = 'consumer'
    """.trimIndent())
    val resources = resolve("src/main/resources").apply { mkdirs() }
    resources.resolve("app.txt").writeText("app")
    resolve(script).writeText("""
        plugins {
            id("java")
            id("io.hndrs.git-properties") version "$version"
        }
    """.trimIndent())
    return Git.init().setDirectory(this).call().use {
        it.commit().setAuthor("Test", "test@example.org").setCommitter("Test", "test@example.org")
            .setMessage("First").setAllowEmpty(true).setSign(false).call().name
    }
}

// Resolve the published marker and its dependencies without TestKit classpath injection.
private fun File.consumerRunner(): GradleRunner = GradleRunner.create()
    .withProjectDir(this)
    .withTestBuildArguments("classes")
