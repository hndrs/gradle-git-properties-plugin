package io.hndrs.gradle.plugin.git.properties.cache

import io.hndrs.gradle.plugin.git.properties.CLOSEST_TAG
import io.hndrs.gradle.plugin.git.properties.COMMIT_COUNT
import io.hndrs.gradle.plugin.git.properties.DESCRIBE
import io.hndrs.gradle.plugin.git.properties.TAGS
import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.assertJarCommit
import io.hndrs.gradle.plugin.git.properties.assertNoTagProperties
import io.hndrs.gradle.plugin.git.properties.commitChange
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.git
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.properties
import io.hndrs.gradle.plugin.git.properties.repository
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.core.spec.style.StringSpec
import io.kotest.datatest.withData
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.shouldBe
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

class UpToDateFunctionalTest : StringSpec({
    "changing the length keeps the task up to date when the abbreviation is excluded" {
        withProject {
            configure("gitProperties { $ABBREV_LENGTH_OPTION; excludeKeys.add('git.commit.id.abbrev') }")
            initialCommit()
            runner(TASK, environment = mapOf("ABBREV_LENGTH" to "7"), buildCache = false).build()
            val changed = runner(TASK, environment = mapOf("ABBREV_LENGTH" to "12"), buildCache = false).build()
            changed.assertConfigurationCacheReused(UP_TO_DATE)
            properties() shouldNotContainKey "git.commit.id.abbrev"
        }
    }

    "git.tags alone lists sorted tags on HEAD and ignores tags on older commits" {
        withProject {
            configure("gitProperties { includeKeys.add('$TAGS') }")
            initialCommit()
            git("tag", "--no-sign", "v1")
            git("commit", "--allow-empty", "-m", "Second")
            git("tag", "--no-sign", "-a", "v2", "-m", "Release")
            git("tag", "--no-sign", "latest")
            git("pack-refs", "--all")
            runner(TASK, buildCache = false).build()
            properties().toMap() shouldBe mapOf(TAGS to "latest,v2")

            git("tag", "--no-sign", "another", "HEAD~1")
            runner(TASK, buildCache = false).build().task(":$TASK")?.outcome shouldBe UP_TO_DATE
            git("commit", "--allow-empty", "-m", "Third")
            runner(TASK, buildCache = false).build()
            properties().shouldBeEmpty()
        }
    }

    "excluded tag properties keep the task up to date when tags change" {
        withProject {
            configure("gitProperties { excludeKeys.addAll('$DESCRIBE', '$TAGS', '$CLOSEST_TAG', '$COMMIT_COUNT') }")
            initialCommit()
            runner(TASK, buildCache = false).build()
            git("tag", "--no-sign", "-a", "v1.0", "-m", "Release")
            runner(TASK, buildCache = false).build().task(":$TASK")?.outcome shouldBe UP_TO_DATE
            properties().assertNoTagProperties()
        }
    }

    withData(mapOf(
        "a new commit updates the jar and reruns the consumer by default" to false,
        "normalization keeps the consumer up to date while the jar changes" to true
    )) { normalize ->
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
                runner("consume", "jar", buildCache = false).build()
                val next = git.commitChange()
                val result = runner("consume", "jar", buildCache = false).build()
                result.assertConfigurationCacheReused(if (normalize) UP_TO_DATE else SUCCESS, ":consume")
                assertJarCommit("git.properties", next.name)
            }
        }
    }
})
