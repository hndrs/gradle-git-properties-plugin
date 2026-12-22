package io.hndrs.gradle.plugin.git.properties

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

private const val DESCRIBE = "git.commit.id.describe"
private const val TAGS = "git.tags"
private const val CLOSEST_TAG = "git.closest.tag.name"
private const val COMMIT_COUNT = "git.closest.tag.commit.count"

class GitDescribeFunctionalTest : StringSpec({
    "adding and deleting an annotated tag refreshes cached properties at the same commit" {
        withProject {
            val commit = repository().use { it.commitChange() }
            runner(TASK).build()
            properties()[DESCRIBE] shouldBe null
            properties()[CLOSEST_TAG] shouldBe null
            properties()[COMMIT_COUNT] shouldBe null
            properties()[TAGS] shouldBe null

            git("tag", "--no-sign", "-a", "v1.0", "-m", "Release")
            val tagged = runner(TASK).build()
            tagged.output shouldContain "Configuration cache entry reused"
            tagged.task(":$TASK")?.outcome shouldBe SUCCESS
            properties()[DESCRIBE] shouldBe "v1.0"
            properties()[CLOSEST_TAG] shouldBe "v1.0"
            properties()[COMMIT_COUNT] shouldBe "0"
            properties()[TAGS] shouldBe "v1.0"

            git("tag", "-d", "v1.0")
            val removed = runner(TASK).build()
            removed.output shouldContain "Configuration cache entry reused"
            removed.task(":$TASK")?.outcome shouldBe FROM_CACHE
            properties()[DESCRIBE] shouldBe null
            properties()[CLOSEST_TAG] shouldBe null
            properties()[COMMIT_COUNT] shouldBe null
            properties()[TAGS] shouldBe null
            properties()["git.commit.id"] shouldBe commit.name
        }
    }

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

    "adding a second tag invalidates the cached file even when the description stays the same" {
        withProject {
            repository().use { it.commitChange() }
            git("tag", "--no-sign", "-a", "release/v1", "-m", "Release")
            runner(TASK).build()
            properties()[DESCRIBE] shouldBe "release/v1"
            properties()[TAGS] shouldBe "release/v1"

            git("tag", "--no-sign", "stable")
            val added = runner(TASK).build()
            added.output shouldContain "Configuration cache entry reused"
            added.task(":$TASK")?.outcome shouldBe SUCCESS
            properties()[DESCRIBE] shouldBe "release/v1"
            properties()[TAGS] shouldBe "release/v1,stable"

            git("tag", "-d", "stable")
            val restored = runner(TASK).build()
            restored.output shouldContain "Configuration cache entry reused"
            restored.task(":$TASK")?.outcome shouldBe FROM_CACHE
            properties()[TAGS] shouldBe "release/v1"
        }
    }

    "adding a second tag keeps the task up to date when only git.tags is excluded" {
        withProject {
            configure("gitProperties { excludeKeys.add('$TAGS') }")
            repository().use { it.commitChange() }
            git("tag", "--no-sign", "-a", "release/v1", "-m", "Release")
            runner(TASK).build()

            git("tag", "--no-sign", "stable")
            val added = runner(TASK).build()

            assertSoftly(added) {
                output shouldContain "Configuration cache entry reused"
                task(":$TASK")?.outcome shouldBe UP_TO_DATE
            }
            assertSoftly(properties()) {
                this[TAGS] shouldBe null
                this[DESCRIBE] shouldBe "release/v1"
                this[CLOSEST_TAG] shouldBe "release/v1"
                this[COMMIT_COUNT] shouldBe "0"
            }

            resolve("build").deleteRecursively()
            runner(TASK).build().task(":$TASK")?.outcome shouldBe FROM_CACHE
        }
    }

    "closest tag fields preserve tag names that look like long descriptions" {
        withProject {
            configure("gitProperties { includeKeys.addAll('$CLOSEST_TAG', '$COMMIT_COUNT') }")
            repository().use { it.commitChange() }
            val tag = "release/v1.2.0-rc-1-12-gabc1234"
            git("tag", "--no-sign", tag)
            runner(TASK).build()
            properties().toMap() shouldBe mapOf(CLOSEST_TAG to tag, COMMIT_COUNT to "0")

            repeat(2) { git("commit", "--allow-empty", "-m", "Next") }
            runner(TASK).build()
            properties().toMap() shouldBe mapOf(CLOSEST_TAG to tag, COMMIT_COUNT to "2")
        }
    }

    "moving a tag off HEAD and back updates tag properties with both caches enabled" {
        withProject {
            repository().use { it.commitChange() }
            git("commit", "--allow-empty", "-m", "Second")
            git("tag", "--no-sign", "stable")
            runner(TASK).build()
            properties()[TAGS] shouldBe "stable"

            git("tag", "--no-sign", "--force", "stable", "HEAD~1")
            val moved = runner(TASK).build()
            moved.output shouldContain "Configuration cache entry reused"
            moved.task(":$TASK")?.outcome shouldBe SUCCESS
            properties()[TAGS] shouldBe null
            properties()[DESCRIBE] shouldBe git("describe", "--tags", "HEAD")
            properties()[CLOSEST_TAG] shouldBe "stable"
            properties()[COMMIT_COUNT] shouldBe "1"

            git("tag", "--no-sign", "--force", "stable", "HEAD")
            val restored = runner(TASK).build()
            restored.output shouldContain "Configuration cache entry reused"
            restored.task(":$TASK")?.outcome shouldBe FROM_CACHE
            properties()[TAGS] shouldBe "stable"
            properties()[DESCRIBE] shouldBe "stable"
            properties()[CLOSEST_TAG] shouldBe "stable"
            properties()[COMMIT_COUNT] shouldBe "0"
        }
    }

    "git.tags alone lists sorted tags on HEAD and ignores tags on older commits" {
        withProject {
            configure("gitProperties { includeKeys.add('$TAGS') }")
            repository().use { it.commitChange() }
            git("tag", "--no-sign", "v1")
            git("commit", "--allow-empty", "-m", "Second")
            git("tag", "--no-sign", "-a", "v2", "-m", "Release")
            git("tag", "--no-sign", "latest")
            git("pack-refs", "--all")
            runner(TASK).build()
            properties().toMap() shouldBe mapOf(TAGS to "latest,v2")

            git("tag", "--no-sign", "another", "HEAD~1")
            runner(TASK).build().task(":$TASK")?.outcome shouldBe UP_TO_DATE
            git("commit", "--allow-empty", "-m", "Third")
            runner(TASK).build()
            properties().isEmpty() shouldBe true
        }
    }

    "excluded tag properties keep the task up to date when tags change" {
        withProject {
            configure("gitProperties { excludeKeys.addAll('$DESCRIBE', '$TAGS', '$CLOSEST_TAG', '$COMMIT_COUNT') }")
            repository().use { it.commitChange() }
            runner(TASK).build()
            git("tag", "--no-sign", "-a", "v1.0", "-m", "Release")
            runner(TASK).build().task(":$TASK")?.outcome shouldBe UP_TO_DATE
            properties()[DESCRIBE] shouldBe null
            properties()[CLOSEST_TAG] shouldBe null
            properties()[COMMIT_COUNT] shouldBe null
            properties()[TAGS] shouldBe null
        }
    }

    "a shallow clone describes only tags reachable within the available history" {
        withProject {
            val source = resolve("source")
            source.repository().use { it.commitChange() }
            source.git("tag", "--no-sign", "-a", "v1.0", "-m", "Release")
            source.git("commit", "--allow-empty", "-m", "Second")
            val clone = resolve("shallow")
            git("clone", "--depth=1", source.toPath().toUri().toString(), "shallow")
            // The tag exists locally, but its commit is beyond the shallow boundary.
            clone.git("fetch", "--depth=1", "origin", "tag", "v1.0")
            configure("generateGitProperties.dotGitDirectory.set(layout.projectDirectory.dir('shallow/.git'))")
            runner(TASK).build()
            properties()[DESCRIBE] shouldBe null
            properties()[CLOSEST_TAG] shouldBe null
            properties()[COMMIT_COUNT] shouldBe null
            properties()[TAGS] shouldBe null
            properties()["git.commit.id"] shouldBe clone.git("rev-parse", "HEAD")

            clone.git("tag", "--no-sign", "-a", "v2.0", "-m", "Release")
            runner(TASK).build()
            properties()[DESCRIBE] shouldBe "v2.0"
            properties()[TAGS] shouldBe "v2.0"
        }
    }
})
