package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import java.io.File

class GitCacheFunctionalTest : StringSpec({
    "a new commit invalidates restored Git properties" {
        withProject {
            repository().use { git ->
                restorePropertiesFromCache(git.commitChange().name)

                val next = git.commitChange()
                runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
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
                runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
                properties()["git.commit.id"] shouldBe commit.name
                properties()["git.build.user.name"] shouldBe "Builder"
            }
        }
    }
})

private fun File.restorePropertiesFromCache(commitId: String) {
    runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
    resolve("build").deleteRecursively()
    runner(TASK).build().task(":$TASK")?.outcome shouldBe FROM_CACHE
    properties()["git.commit.id"] shouldBe commitId
}
