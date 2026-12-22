package io.hndrs.gradle.plugin.git.properties.cache

import io.hndrs.gradle.plugin.git.properties.CLOSEST_TAG
import io.hndrs.gradle.plugin.git.properties.COMMIT_COUNT
import io.hndrs.gradle.plugin.git.properties.DESCRIBE
import io.hndrs.gradle.plugin.git.properties.TAGS
import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.assertNoTagProperties
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.git
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.properties
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.shouldBe
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

class TagBuildCacheFunctionalTest : StringSpec({
    "adding and deleting an annotated tag refreshes cached properties at the same commit" {
        withProject {
            val commit = initialCommit()
            runner(TASK).build()
            properties().assertNoTagProperties()

            git("tag", "--no-sign", "-a", "v1.0", "-m", "Release")
            val tagged = runner(TASK).build()
            tagged.assertConfigurationCacheReused(SUCCESS)
            assertSoftly(properties()) {
                this[DESCRIBE] shouldBe "v1.0"
                this[CLOSEST_TAG] shouldBe "v1.0"
                this[COMMIT_COUNT] shouldBe "0"
                this[TAGS] shouldBe "v1.0"
            }

            git("tag", "-d", "v1.0")
            val removed = runner(TASK).build()
            removed.assertConfigurationCacheReused(FROM_CACHE)
            assertSoftly(properties()) {
                assertNoTagProperties()
                this["git.commit.id"] shouldBe commit.name
            }
        }
    }

    "adding a second tag invalidates the cached file even when the description stays the same" {
        withProject {
            initialCommit()
            git("tag", "--no-sign", "-a", "release/v1", "-m", "Release")
            runner(TASK).build()
            assertSoftly(properties()) {
                this[DESCRIBE] shouldBe "release/v1"
                this[TAGS] shouldBe "release/v1"
            }

            git("tag", "--no-sign", "stable")
            val added = runner(TASK).build()
            added.assertConfigurationCacheReused(SUCCESS)
            assertSoftly(properties()) {
                this[DESCRIBE] shouldBe "release/v1"
                this[TAGS] shouldBe "release/v1,stable"
            }

            git("tag", "-d", "stable")
            val restored = runner(TASK).build()
            restored.assertConfigurationCacheReused(FROM_CACHE)
            properties()[TAGS] shouldBe "release/v1"
        }
    }

    "adding a second tag keeps the task up to date when only git.tags is excluded" {
        withProject {
            configure("gitProperties { excludeKeys.add('$TAGS') }")
            initialCommit()
            git("tag", "--no-sign", "-a", "release/v1", "-m", "Release")
            runner(TASK).build()

            git("tag", "--no-sign", "stable")
            val added = runner(TASK).build()

            added.assertConfigurationCacheReused(UP_TO_DATE)
            assertSoftly(properties()) {
                this shouldNotContainKey TAGS
                this[DESCRIBE] shouldBe "release/v1"
                this[CLOSEST_TAG] shouldBe "release/v1"
                this[COMMIT_COUNT] shouldBe "0"
            }

            resolve("build").deleteRecursively()
            runner(TASK).build().task(":$TASK")?.outcome shouldBe FROM_CACHE
        }
    }

    "moving a tag off HEAD and back updates tag properties with both caches enabled" {
        withProject {
            initialCommit()
            git("commit", "--allow-empty", "-m", "Second")
            git("tag", "--no-sign", "stable")
            runner(TASK).build()
            properties()[TAGS] shouldBe "stable"

            git("tag", "--no-sign", "--force", "stable", "HEAD~1")
            val moved = runner(TASK).build()
            moved.assertConfigurationCacheReused(SUCCESS)
            assertSoftly(properties()) {
                this shouldNotContainKey TAGS
                this[DESCRIBE] shouldBe git("describe", "--tags", "HEAD")
                this[CLOSEST_TAG] shouldBe "stable"
                this[COMMIT_COUNT] shouldBe "1"
            }

            git("tag", "--no-sign", "--force", "stable", "HEAD")
            val restored = runner(TASK).build()
            restored.assertConfigurationCacheReused(FROM_CACHE)
            assertSoftly(properties()) {
                this[TAGS] shouldBe "stable"
                this[DESCRIBE] shouldBe "stable"
                this[CLOSEST_TAG] shouldBe "stable"
                this[COMMIT_COUNT] shouldBe "0"
            }
        }
    }
})
