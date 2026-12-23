package io.hndrs.gradle.plugin.git.properties.cache

import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.git
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.file.shouldExist
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE
import java.io.File

class MetadataConfigurationCacheFunctionalTest : StringSpec({
    "a JAR named with the commit ID follows HEAD and reuses configuration on the next build" {
        withProject {
            val first = initialCommit().name.take(7)
            configureClassifier("commit.idAbbrev")
            buildJar(first)

            git("commit", "--allow-empty", "-m", "Next")
            val next = git("rev-parse", "HEAD").take(7)
            buildJar(next)
            resolve("build/libs/app-$first.jar").shouldExist()
            buildJar(next).assertConfigurationCacheReused(UP_TO_DATE, ":jar")
        }
    }

    "a JAR named with the build email reuses configuration when only the username changes" {
        withProject {
            initialCommit()
            git("config", "user.name", "First")
            git("config", "user.email", "one@example.org")
            configureClassifier("build.user.email")
            buildJar("one@example.org")

            git("config", "user.name", "Second")
            buildJar("one@example.org").assertConfigurationCacheReused(UP_TO_DATE, ":jar")

            git("config", "user.email", "two@example.org")
            buildJar("two@example.org")
        }
    }

    "a JAR named with the closest tag reuses configuration when only the distance changes" {
        withProject {
            initialCommit()
            git("tag", "--no-sign", "v1")
            configureClassifier("closestTag.name")
            buildJar("v1")

            git("commit", "--allow-empty", "-m", "Next")
            buildJar("v1").assertConfigurationCacheReused(UP_TO_DATE, ":jar")

            git("tag", "--no-sign", "v2")
            buildJar("v2")
        }
    }

    "reading the author during configuration ignores other commit details" {
        withProject {
            initialCommit()
            configure("println 'Author ' + gitProperties.metadata.commit.user.name.get()")
            runner("help").build().output shouldContain "Author Developer"

            git("commit", "--allow-empty", "--author=Developer <dev@example.org>", "-m", "Next")
            runner("help").build().output shouldContain "Configuration cache entry reused"

            git("commit", "--allow-empty", "--author=Another <dev@example.org>", "-m", "New author")
            runner("help").build().output shouldContain "Author Another"
        }
    }
})

private fun File.configureClassifier(path: String) {
    configure("""
        apply plugin: 'java'
        gitProperties { includeInResources.set(false) }
        tasks.jar { archiveClassifier.set(gitProperties.metadata.$path) }
    """.trimIndent())
    resolve("src/main/resources").apply { mkdirs() }.resolve("app.txt").writeText("app")
}

private fun File.buildJar(classifier: String) = runner("jar").build().also { result ->
    assertSoftly {
        result.task(":$TASK") shouldBe null
        resolve("build/libs/app-$classifier.jar").shouldExist()
    }
}
