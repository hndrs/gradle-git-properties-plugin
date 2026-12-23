package io.hndrs.gradle.plugin.git.properties.cache

import io.hndrs.gradle.plugin.git.properties.GENERATED
import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.assertJarCommit
import io.hndrs.gradle.plugin.git.properties.commitChange
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.configureBoot
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.properties
import io.hndrs.gradle.plugin.git.properties.repository
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.file.shouldNotExist
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE
import java.io.File
import java.util.zip.ZipFile

class ConfigurationCacheFunctionalTest : StringSpec({
    "the report runs the branch producer on cache reuse without scheduling generation" {
        withProject {
            initialCommit()
            configure("""
                abstract class WriteBranch extends DefaultTask {
                    @OutputFile abstract RegularFileProperty getBranchFile()
                    @TaskAction void writeBranch() { branchFile.get().asFile.text = 'from-file' }
                }
                def producer = tasks.register('writeBranch', WriteBranch) {
                    branchFile.set(layout.buildDirectory.file('branch.txt'))
                }
                gitProperties {
                    branchName.set(producer.flatMap { it.branchFile }.map { it.asFile.text })
                }
            """.trimIndent())
            runner("gitPropertiesReport", buildCache = false).build().output shouldContain "from-file"
            resolve("build/branch.txt").writeText("stale")
            val result = runner("gitPropertiesReport", buildCache = false).build()
            assertSoftly(result) {
                output shouldContain "Configuration cache entry reused"
                output shouldContain "from-file"
                task(":writeBranch")?.outcome shouldBe SUCCESS
                task(":$TASK") shouldBe null
            }
        }
    }

    "the report refreshes the branch source and commit when reusing the configuration cache" {
        withProject {
            repository().use { git ->
                git.commitChange()
                val github = mapOf("GITHUB_ACTIONS" to "true", "GITHUB_HEAD_REF" to "feature/login")
                runner("gitPropertiesReport", environment = github, buildCache = false).build().output shouldContain
                    "GitHub Actions (GITHUB_HEAD_REF)"

                val next = git.commitChange()
                val azure = mapOf("TF_BUILD" to "True", "BUILD_SOURCEBRANCH" to "refs/heads/feature/login")
                val result = runner("gitPropertiesReport", environment = azure, buildCache = false).build()
                assertSoftly(result.output) {
                    this shouldContain "Configuration cache entry reused"
                    this shouldContain "Azure Pipelines (BUILD_SOURCEBRANCH)"
                    this shouldContain "feature/login"
                    this shouldContain next.name.take(7)
                }
                resolve(GENERATED).shouldNotExist()
            }
        }
    }

    "CI branch changes refresh the file without reconfiguring the build" {
        withProject {
            initialCommit()
            val ci = mapOf("CI" to "true", "GITHUB_REF_NAME" to "develop")
            runner(TASK, buildCache = false).build()
            properties()["git.branch"] shouldBe "main"

            assertBranchOnReuse("develop", ci)
            assertBranchOnReuse("feature", ci + ("GITHUB_HEAD_REF" to "feature"))
            assertBranchOnReuse("main", emptyMap())
        }
    }

    "a branch override stays up to date when the CI branch changes" {
        withProject {
            configure("gitProperties { branchName.set('release') }")
            initialCommit()
            val ci = mapOf("GITLAB_CI" to "true", "CI_COMMIT_REF_NAME" to "feature")
            runner(TASK, environment = ci, buildCache = false).build()
            val local = runner(TASK, buildCache = false).build()
            local.assertConfigurationCacheReused(UP_TO_DATE)
            properties()["git.branch"] shouldBe "release"
        }
    }

    "removing a provider override restores CI branch tracking" {
        withProject {
            configure("gitProperties { branchName.set(providers.environmentVariable('BRANCH_OVERRIDE')) }")
            initialCommit()
            val ci = mapOf("TRAVIS" to "true", "TRAVIS_BRANCH" to "one")
            runner(TASK, environment = ci, buildCache = false).build()
            properties()["git.branch"] shouldBe "one"

            assertBranchOnReuse("release", ci + ("BRANCH_OVERRIDE" to "release"))
            assertBranchOnReuse("one", ci)
            assertBranchOnReuse("two", ci + ("TRAVIS_BRANCH" to "two"))
        }
    }

    "custom paths survive a local branch switch at the same commit" {
        withProject {
            configure("""
                gitProperties {
                    dotGitDirectory.set(layout.projectDirectory.dir('checkout/.git'))
                    output.set(layout.buildDirectory.file('custom/git.properties'))
                }
            """.trimIndent())
            val output = "build/custom/git.properties"
            resolve("checkout").repository().use { git ->
                val commit = git.commitChange()
                runner(TASK, buildCache = false).build()
                properties(output)["git.branch"] shouldBe "main"

                git.checkout().setCreateBranch(true).setName("feature").call()
                val changed = runner(TASK, buildCache = false).build()
                changed.assertConfigurationCacheReused(SUCCESS)
                assertSoftly(properties(output)) {
                    this["git.commit.id"] shouldBe commit.name
                    this["git.branch"] shouldBe "feature"
                }
                resolve(GENERATED).shouldNotExist()
            }
        }
    }

    "subprojects use the root checkout and their own build directory on reuse" {
        withProject {
            resolve("settings.gradle").appendText("\ninclude 'app'\n")
            resolve("build.gradle").writeText("")
            val app = resolve("app").apply { mkdirs() }
            app.configure("layout.buildDirectory.set(layout.projectDirectory.dir('out'))")
            repository().use { git ->
                val first = git.commitChange()
                runner(":app:$TASK", buildCache = false).build()
                val output = "out/generated/resources/git/git.properties"
                app.properties(output)["git.commit.id"] shouldBe first.name

                val next = git.commitChange()
                val changed = runner(":app:$TASK", buildCache = false).build()
                changed.assertConfigurationCacheReused(SUCCESS, ":app:$TASK")
                app.properties(output)["git.commit.id"] shouldBe next.name
            }
        }
    }

    "switching between local and CI builds keeps the JAR in sync with resource inclusion" {
        withProject {
            configure("""
                apply plugin: 'java'
                // Another plugin may realise this task before gitProperties is configured.
                tasks.named('processResources').get()
                gitProperties {
                    includeInResources.set(providers.environmentVariable('CI').map { it.toBoolean() }.orElse(false))
                }
            """.trimIndent())
            val ci = mapOf("CI" to "true")
            repository().use { git ->
                git.commitChange()
                runner(TASK, buildCache = false).build()
                runner("jar", buildCache = false).build().task(":$TASK") shouldBe null

                val next = git.commitChange()
                val enabled = runner("jar", environment = ci, buildCache = false).build()
                assertJarCommit("git.properties", next.name)
                enabled.task(":$TASK")?.outcome shouldBe SUCCESS
                runner("jar", environment = ci, buildCache = false).build().assertConfigurationCacheReused(UP_TO_DATE)

                val disabled = runner("jar", buildCache = false).build()
                disabled.task(":$TASK") shouldBe null
                resolve("build/resources/main/git.properties").shouldNotExist()
                ZipFile(resolve("build/libs/app.jar")).use { jar ->
                    jar.getEntry("git.properties") shouldBe null
                }
            }
        }
    }

    "provider-backed selection can change when reusing the configuration cache" {
        withProject {
            configure("gitProperties { includeKeys.add(providers.environmentVariable('SELECTED_KEY')) }")
            val commit = initialCommit()
            runner(TASK, environment = mapOf("SELECTED_KEY" to "git.commit.id"), buildCache = false).build()
            properties().toMap() shouldBe mapOf("git.commit.id" to commit.name)

            val changed = runner(TASK, environment = mapOf("SELECTED_KEY" to "git.branch"), buildCache = false).build()
            changed.assertConfigurationCacheReused(SUCCESS)
            properties().toMap() shouldBe mapOf("git.branch" to "main")
        }
    }

    "a missing checkout fails by default and recovers after a skipped generation" {
        withProject {
            runner(TASK, buildCache = false).buildAndFail().output shouldContain "Cannot read Git metadata"
            configure("gitProperties { continueOnError.set(true) }")
            runner(TASK, buildCache = false).build()
            resolve(GENERATED).shouldNotExist()

            val commit = initialCommit()
            val recovered = runner(TASK, buildCache = false).build()
            recovered.assertConfigurationCacheReused(SUCCESS)
            properties()["git.commit.id"] shouldBe commit.name
        }
    }

    "opting out keeps generation available without requiring Git to run tests" {
        withProject {
            configure("""
                apply plugin: 'java'
                gitProperties { includeInResources.set(false) }
            """.trimIndent())
            runner("test", buildCache = false).build().task(":$TASK") shouldBe null

            val commit = initialCommit()
            runner(TASK, buildCache = false).build().task(":$TASK")?.outcome shouldBe SUCCESS
            properties()["git.commit.id"] shouldBe commit.name

            val result = runner("test", buildCache = false).build()
            assertSoftly(result) {
                output shouldContain "Configuration cache entry reused"
                task(":$TASK") shouldBe null
            }
            resolve("build/resources/main/git.properties").shouldNotExist()
        }
    }

    if (System.getProperty("testGradleVersion") == null) {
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
                    runner("test", buildCache = false).build().task(":$TASK") shouldBe null
                    runner("test", "bootJar", buildCache = false).build()
                    val next = git.commitChange()
                    val result = runner("test", "bootJar", buildCache = false).build()
                    result.assertConfigurationCacheReused(SUCCESS)
                    resolve("build/resources/main/git.properties").shouldNotExist()
                    assertJarCommit("BOOT-INF/classes/git.properties", next.name)
                }
            }
        }
    }
})

private fun File.assertBranchOnReuse(expected: String, environment: Map<String, String>) {
    val result = runner(TASK, environment = environment, buildCache = false).build()
    result.assertConfigurationCacheReused(SUCCESS)
    properties()["git.branch"] shouldBe expected
}
