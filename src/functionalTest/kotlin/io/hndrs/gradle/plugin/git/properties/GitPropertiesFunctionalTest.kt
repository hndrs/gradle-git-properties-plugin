package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.FAILED
import org.gradle.testkit.runner.TaskOutcome.SUCCESS

class GitPropertiesFunctionalTest : StringSpec({
    "generates properties from the current commit" {
        withProject {
            val commit = repository().use { it.commitChange() }
            runner(TASK).build().task(":$TASK")?.outcome shouldBe SUCCESS
            properties()["git.commit.id"] shouldBe commit.name
        }
    }

    "classes generates the main resource when Java is applied" {
        withProject {
            configure("apply plugin: 'java'")
            repository().use { it.commitChange() }
            runner("classes").build().task(":$TASK")?.outcome shouldBe SUCCESS
            resolve(GENERATED).exists() shouldBe true
            resolve("build/resources/main/git.properties").exists() shouldBe true
        }
    }

    "fails on a repository without a commit" {
        withProject {
            repository().close()
            runner(TASK).buildAndFail().task(":$TASK")?.outcome shouldBe FAILED
        }
    }

    "continues after an empty repository error when requested" {
        withProject {
            repository().close()
            val result = runner(TASK, "--continue-on-error").build()
            result.task(":$TASK")?.outcome shouldBe SUCCESS
            result.output shouldContain "Skipping git.properties."
            resolve(GENERATED).exists() shouldBe false
        }
    }
})
