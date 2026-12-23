package io.hndrs.gradle.plugin.git.properties.cache

import io.hndrs.gradle.plugin.git.properties.GENERATED
import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.assertJarCommit
import io.hndrs.gradle.plugin.git.properties.commitChange
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.git
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.properties
import io.hndrs.gradle.plugin.git.properties.repository
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.file.shouldNotExist
import io.kotest.matchers.shouldBe
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE
import java.io.File
import java.util.zip.ZipFile

class BuildCacheFunctionalTest : StringSpec({
    "a separate checkout restores identical Git properties from a shared build cache" {
        withProject {
            val first = this
            val commit = initialCommit()
            val selection = "gitProperties { includeKeys.add('git.commit.id') }"
            configure(selection)
            runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
            val expected = resolve(GENERATED).readBytes()
            val cache = resolve("cache").toURI()

            withProject {
                git("clone", "--quiet", "--no-local", first.absolutePath, "checkout")
                resolve("settings.gradle").appendText("\nbuildCache { local { directory = file(uri('$cache')) } }\n")
                configure("""
                    $selection
                    gitProperties { dotGitDirectory.set(layout.projectDirectory.dir('checkout/.git')) }
                """.trimIndent())

                runner(TASK).build().task(":$TASK")?.outcome shouldBe FROM_CACHE
                properties()["git.commit.id"] shouldBe commit.name
                resolve(GENERATED).readBytes() shouldBe expected
            }
        }
    }

    "changing the branch override preserves cached output when only the commit ID is selected" {
        withProject {
            val commit = initialCommit()
            configure("""
                gitProperties {
                    branchName.set(providers.environmentVariable('BRANCH_OVERRIDE'))
                    includeKeys.add('git.commit.id')
                }
            """.trimIndent())
            fun build(branch: String) = runner(TASK, environment = mapOf("BRANCH_OVERRIDE" to branch)).build()

            build("feature/one").task(":$TASK")?.outcome shouldBe SUCCESS
            build("feature/two").assertConfigurationCacheReused(UP_TO_DATE)
            resolve(GENERATED).delete()
            build("feature/three").assertConfigurationCacheReused(FROM_CACHE)
            properties().toMap() shouldBe mapOf("git.commit.id" to commit.name)
        }
    }

    "a new commit invalidates restored Git properties" {
        withProject {
            repository().use { git ->
                restorePropertiesFromCache(git.commitChange().name)

                val next = git.commitChange()
                val changed = runner(TASK).build()
                changed.assertConfigurationCacheReused(SUCCESS)
                properties()["git.commit.id"] shouldBe next.name
            }
        }
    }

    "a Git config change invalidates restored properties without a new commit" {
        withProject {
            repository().use { git ->
                val commit = git.commitChange()
                git.repository.config.apply {
                    setString("user", null, "name", "Original")
                    save()
                }
                restorePropertiesFromCache(commit.name)
                properties()["git.build.user.name"] shouldBe "Original"

                git.repository.config.apply {
                    setString("user", null, "name", "Builder")
                    save()
                }
                val changed = runner(TASK).build()
                changed.assertConfigurationCacheReused(SUCCESS)
                assertSoftly(properties()) {
                    this["git.commit.id"] shouldBe commit.name
                    this["git.build.user.name"] shouldBe "Builder"
                }
            }
        }
    }

    "an external Git config change invalidates cached metadata" {
        withProject {
            val config = resolve("builder.cfg")
            config.writeText("[user]\n name = Original\n")
            repository().use { git ->
                git.commitChange()
                git.repository.config.apply {
                    setString("include", null, "path", config.absolutePath)
                    save()
                }
            }
            runner(TASK).build()
            properties()["git.build.user.name"] shouldBe "Original"
            config.writeText("[user]\n name = Replacement\n")
            resolve("build").deleteRecursively()
            val result = runner(TASK).build()
            result.assertConfigurationCacheReused(SUCCESS)
            properties()["git.build.user.name"] shouldBe "Replacement"

            resolve(".git/irrelevant").writeText("noise")
            resolve("build").deleteRecursively()
            runner(TASK).build().task(":$TASK")?.outcome shouldBe FROM_CACHE
        }
    }

    "a provider can switch repositories when reusing the configuration and build caches" {
        withProject {
            val first = initialCommit()
            val second = resolve("other").repository().use {
                it.commitChange()
                it.commitChange()
            }
            configure("""
                gitProperties {
                    dotGitDirectory.set(layout.projectDirectory.dir(providers.environmentVariable('GIT_PATH')))
                }
            """.trimIndent())
            val root = mapOf("GIT_PATH" to ".git")
            runner(TASK, environment = root).build()
            properties()["git.commit.id"] shouldBe first.name

            val changed = runner(TASK, environment = mapOf("GIT_PATH" to "other/.git")).build()
            changed.assertConfigurationCacheReused(SUCCESS)
            properties()["git.commit.id"] shouldBe second.name

            val restored = runner(TASK, environment = root).build()
            restored.assertConfigurationCacheReused(FROM_CACHE)
            properties()["git.commit.id"] shouldBe first.name
        }
    }

    "CI branch changes on a detached HEAD reuse the configuration and the correct cached output" {
        withProject {
            initialCommit()
            git("checkout", "--detach")
            val azure = mapOf(
                "TF_BUILD" to "True", "BUILD_SOURCEBRANCH" to "refs/pull/42/merge",
                "SYSTEM_PULLREQUEST_SOURCEBRANCH" to "refs/heads/fix/login"
            )
            runner(TASK, environment = azure).build()
            properties()["git.branch"] shouldBe "fix/login"

            val jenkins = mapOf("JOB_NAME" to "app", "BRANCH_NAME" to "fix/login")
            val same = runner(TASK, environment = jenkins).build()
            same.assertConfigurationCacheReused(UP_TO_DATE)

            val changed = runner(TASK, environment = jenkins + ("BRANCH_NAME" to "main")).build()
            changed.assertConfigurationCacheReused(SUCCESS)
            properties()["git.branch"] shouldBe "main"

            val restored = runner(TASK, environment = azure).build()
            withClue("Returning to the original Azure branch after the Jenkins build") {
                restored.assertConfigurationCacheReused(FROM_CACHE)
                properties()["git.branch"] shouldBe "fix/login"
            }
        }
    }

    "only selected metadata affects up-to-date checks and cache reuse" {
        withProject {
            configure("""
                gitProperties {
                    includeKeys.addAll('git.branch', 'git.commit.id.abbrev')
                    excludeKeys.add('git.branch')
                }
            """.trimIndent())
            repository().use { git ->
                val first = git.commitChange()
                runner(TASK).build()
                val ci = mapOf("CI" to "true", "GITHUB_REF_NAME" to "feature")
                val unchanged = runner(TASK, environment = ci).build()
                unchanged.assertConfigurationCacheReused(UP_TO_DATE)

                resolve("build").deleteRecursively()
                runner(TASK, environment = ci).build().task(":$TASK")?.outcome shouldBe FROM_CACHE
                properties().toMap() shouldBe mapOf("git.commit.id.abbrev" to first.name.take(7))

                val next = git.commitChange()
                runner(TASK, environment = ci).build().task(":$TASK")?.outcome shouldBe SUCCESS
                properties().toMap() shouldBe mapOf("git.commit.id.abbrev" to next.name.take(7))
            }
        }
    }

    "changing the length updates only the abbreviation and restores the correct cached output" {
        withProject {
            configure("gitProperties { $ABBREV_LENGTH_OPTION }")
            val commit = repository().use { repo ->
                repo.commitChange()
                repo.tag().setName("v1").setAnnotated(false).call()
                repo.commitChange()
            }
            val short = mapOf("ABBREV_LENGTH" to "2")
            runner(TASK, environment = short).build()
            val original = properties().toMap()
            assertSoftly(original) {
                this["git.commit.id.abbrev"] shouldBe commit.name.take(2)
                this["git.commit.id.describe"] shouldBe git("describe", "--tags", "HEAD")
            }

            val changed = runner(TASK, environment = mapOf("ABBREV_LENGTH" to "40")).build()
            changed.assertConfigurationCacheReused(SUCCESS)
            properties().toMap() shouldBe original + ("git.commit.id.abbrev" to commit.name)

            val restored = runner(TASK, environment = short).build()
            restored.task(":$TASK")?.outcome shouldBe FROM_CACHE
            properties().toMap() shouldBe original
        }
    }

    "a failed Git read clears stale resources until the original commit is restored from cache" {
        withProject {
            configure("""
                apply plugin: 'java'
                gitProperties { continueOnError.set(true) }
            """.trimIndent())
            val commit = initialCommit()
            runner("jar").build()
            val jar = resolve("build/libs/app.jar")
            assertJarCommit("git.properties", commit.name)

            git("checkout", "--orphan", "empty")
            runner("jar").build()
            resolve(GENERATED).shouldNotExist()
            ZipFile(jar).use { it.getEntry("git.properties") } shouldBe null

            runner("clean", "jar").build()
            ZipFile(jar).use { it.getEntry("git.properties") } shouldBe null

            git("checkout", "main")
            runner("jar").build().assertConfigurationCacheReused(FROM_CACHE)
            assertJarCommit("git.properties", commit.name)
        }
    }
})

private fun File.restorePropertiesFromCache(commitId: String) {
    runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
    resolve("build").deleteRecursively()
    runner(TASK).build().task(":$TASK")?.outcome shouldBe FROM_CACHE
    properties()["git.commit.id"] shouldBe commitId
}
