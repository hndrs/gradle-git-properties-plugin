package io.hndrs.gradle.plugin.git.properties.behavior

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
import io.hndrs.gradle.plugin.git.properties.repository
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.shouldBe

class GitDescribeFunctionalTest : StringSpec({
    "git describe --tags uses a closer lightweight tag and ignores local edits" {
        withProject {
            configure("gitProperties { includeKeys.add('$DESCRIBE') }")
            repository().close()
            resolve("tracked").writeText("original")
            git("add", "tracked")
            git("commit", "-m", "First")
            git("tag", "--no-sign", "-a", "v1.0", "-m", "Release")
            git("commit", "--allow-empty", "-m", "Second")
            resolve("tracked").writeText("modified")
            runner(TASK).build()
            properties().toMap() shouldBe mapOf(DESCRIBE to git("describe", "--tags", "HEAD"))

            git("tag", "--no-sign", "v1.1")
            git("commit", "--allow-empty", "-m", "Third")
            runner(TASK).build()
            properties().toMap() shouldBe mapOf(DESCRIBE to git("describe", "--tags", "HEAD"))
        }
    }

    "closest tag fields preserve tag names that look like long descriptions" {
        withProject {
            configure("gitProperties { includeKeys.addAll('$CLOSEST_TAG', '$COMMIT_COUNT') }")
            initialCommit()
            val tag = "release/v1.2.0-rc-1-12-gabc1234"
            git("tag", "--no-sign", tag)
            runner(TASK).build()
            properties().toMap() shouldBe mapOf(CLOSEST_TAG to tag, COMMIT_COUNT to "0")

            repeat(2) { git("commit", "--allow-empty", "-m", "Next") }
            runner(TASK).build()
            properties().toMap() shouldBe mapOf(CLOSEST_TAG to tag, COMMIT_COUNT to "2")
        }
    }

    "the closest tag ignores a nearer tag ahead of HEAD" {
        withProject {
            initialCommit()
            git("tag", "--no-sign", "v1")
            repeat(3) { git("commit", "--allow-empty", "-m", "Next") }
            git("tag", "--no-sign", "v2")
            git("checkout", "--detach", "HEAD~1")

            runner(TASK).build()

            assertSoftly(properties()) {
                this[CLOSEST_TAG] shouldBe "v1"
                this[COMMIT_COUNT] shouldBe "2"
                this[DESCRIBE] shouldBe git("describe", "--tags", "HEAD")
                this shouldNotContainKey TAGS
            }
        }
    }

    "a shallow clone describes only tags reachable within the available history" {
        withProject {
            val source = resolve("source")
            source.initialCommit()
            source.git("tag", "--no-sign", "-a", "v1.0", "-m", "Release")
            source.git("commit", "--allow-empty", "-m", "Second")
            val clone = resolve("shallow")
            git("clone", "--depth=1", source.toPath().toUri().toString(), "shallow")
            // The tag exists locally, but its commit is beyond the shallow boundary.
            clone.git("fetch", "--depth=1", "origin", "tag", "v1.0")
            configure("generateGitProperties.dotGitDirectory.set(layout.projectDirectory.dir('shallow/.git'))")
            runner(TASK).build()
            assertSoftly(properties()) {
                assertNoTagProperties()
                this["git.commit.id"] shouldBe clone.git("rev-parse", "HEAD")
            }

            clone.git("tag", "--no-sign", "-a", "v2.0", "-m", "Release")
            runner(TASK).build()
            assertSoftly(properties()) {
                this[DESCRIBE] shouldBe "v2.0"
                this[TAGS] shouldBe "v2.0"
            }
        }
    }
})
