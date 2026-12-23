package io.hndrs.gradle.plugin.git.properties.behavior

import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.properties
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class CommitIdAbbrevLengthFunctionalTest : StringSpec({
    "uses the configured prefix without shortening the full commit ID" {
        withProject {
            configure("gitProperties { commitIdAbbrevLength.set(12) }")
            val commit = initialCommit()

            runner(TASK).build()

            assertSoftly(properties()) {
                this["git.commit.id"] shouldBe commit.name
                this["git.commit.id.abbrev"] shouldBe commit.name.take(12)
            }
        }
    }

    withData(nameFn = { "rejects abbreviation length $it even with continueOnError enabled" }, 1, 41) { invalid ->
        withProject {
            configure("gitProperties { commitIdAbbrevLength.set($invalid); continueOnError.set(true) }")
            val failed = runner(TASK).buildAndFail()
            failed.output shouldContain "commitIdAbbrevLength must be between 2 and 40"
        }
    }
})
