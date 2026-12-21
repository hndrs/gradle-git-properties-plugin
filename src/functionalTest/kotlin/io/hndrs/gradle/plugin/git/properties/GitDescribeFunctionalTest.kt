package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

private const val DESCRIBE = "git.commit.id.describe"

class GitDescribeFunctionalTest : StringSpec({
    "adding and deleting an annotated tag refreshes cached properties at the same commit" {
        withProject {
            val commit = repository().use { it.commitChange() }
            runner(TASK).build()
            properties()[DESCRIBE] shouldBe null

            git("tag", "--no-sign", "-a", "v1.0", "-m", "Release")
            val tagged = runner(TASK).build()
            tagged.output shouldContain "Configuration cache entry reused"
            tagged.task(":$TASK")?.outcome shouldBe SUCCESS
            properties()[DESCRIBE] shouldBe "v1.0"

            git("tag", "-d", "v1.0")
            val removed = runner(TASK).build()
            removed.output shouldContain "Configuration cache entry reused"
            removed.task(":$TASK")?.outcome shouldBe FROM_CACHE
            properties()[DESCRIBE] shouldBe null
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

    "excluded descriptions keep the task up to date when tags change" {
        withProject {
            configure("gitProperties { excludeKeys.add('$DESCRIBE') }")
            repository().use { it.commitChange() }
            runner(TASK).build()
            git("tag", "--no-sign", "-a", "v1.0", "-m", "Release")
            runner(TASK).build().task(":$TASK")?.outcome shouldBe UP_TO_DATE
            properties()[DESCRIBE] shouldBe null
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
            properties()["git.commit.id"] shouldBe clone.git("rev-parse", "HEAD")

            clone.git("tag", "--no-sign", "-a", "v2.0", "-m", "Release")
            runner(TASK).build()
            properties()[DESCRIBE] shouldBe "v2.0"
        }
    }
})
