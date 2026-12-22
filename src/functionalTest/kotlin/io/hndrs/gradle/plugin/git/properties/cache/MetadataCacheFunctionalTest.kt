package io.hndrs.gradle.plugin.git.properties.cache

import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.git
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

class MetadataCacheFunctionalTest : StringSpec({
    "commit and tag inputs invalidate their consumers independently" {
        withProject {
            val first = initialCommit()
            configure("""
                @CacheableTask
                abstract class WriteRevision extends DefaultTask {
                    @Input abstract Property<String> getRevision()
                    @OutputFile abstract RegularFileProperty getDestination()

                    @TaskAction void write() {
                        destination.get().asFile.text = revision.get()
                    }
                }
                tasks.register('releaseTag', WriteRevision) {
                    revision.set(gitProperties.metadata.closestTag.name.orElse('untagged'))
                    destination.set(layout.buildDirectory.file('releaseTag'))
                }
                tasks.register('revision', WriteRevision) {
                    revision.set(gitProperties.metadata.commit.id)
                    destination.set(layout.buildDirectory.file('revision'))
                }
            """.trimIndent())
            val output = resolve("build/revision")
            runner("revision", "releaseTag").build().task(":$TASK") shouldBe null
            output.readText() shouldBe first.name
            val tag = resolve("build/releaseTag")
            tag.readText() shouldBe "untagged"

            git("tag", "v1")
            git("checkout", "-b", "feature")
            assertSoftly(runner("revision", "releaseTag").build()) {
                this.output shouldContain "Configuration cache entry reused"
                task(":revision")?.outcome shouldBe UP_TO_DATE
                task(":releaseTag")?.outcome shouldBe SUCCESS
            }
            tag.readText() shouldBe "v1"
            output.delete()
            runner("revision", "releaseTag").build().task(":revision")?.outcome shouldBe FROM_CACHE

            git("commit", "--allow-empty", "-m", "Next")
            assertSoftly(runner("revision", "releaseTag").build()) {
                this.output shouldContain "Configuration cache entry reused"
                task(":revision")?.outcome shouldBe SUCCESS
            }
            output.readText() shouldBe git("rev-parse", "HEAD")
        }
    }
})
