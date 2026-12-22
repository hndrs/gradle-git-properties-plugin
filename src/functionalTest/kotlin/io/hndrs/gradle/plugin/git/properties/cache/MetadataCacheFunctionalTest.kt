package io.hndrs.gradle.plugin.git.properties.cache

import io.hndrs.gradle.plugin.git.properties.CLOSEST_TAG
import io.hndrs.gradle.plugin.git.properties.GENERATED
import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.git
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.properties
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.gradle.testkit.runner.TaskOutcome.FROM_CACHE
import org.gradle.testkit.runner.TaskOutcome.SUCCESS
import org.gradle.testkit.runner.TaskOutcome.UP_TO_DATE

class MetadataCacheFunctionalTest : StringSpec({
    withData(mapOf(
        "unused metadata does not track an excluded build user" to "",
        "referencing a provider without resolving it does not track an excluded build user" to
            "def unused = gitProperties.metadata.build.user.name"
    )) { reference ->
        withProject {
            initialCommit()
            configure("""
                gitProperties { excludeKeys.add('git.build.user.name') }
                $reference
            """.trimIndent())
            git("config", "user.name", "First")
            runner(TASK).build()
            resolve(GENERATED).readText() shouldNotContain "git.build.user.name="

            git("config", "user.name", "Second")
            runner(TASK).build().assertConfigurationCacheReused(UP_TO_DATE)
            resolve(GENERATED).delete()
            runner(TASK).build().assertConfigurationCacheReused(FROM_CACHE)
        }
    }

    "only the task consuming the excluded build user reruns when the name changes" {
        withProject {
            initialCommit()
            git("config", "user.email", "unchanged@example.org")
            git("config", "user.name", "First")
            configure("""
                apply plugin: 'java'
                gitProperties { excludeKeys.add('git.build.user.name') }
                $writeValueTask
                tasks.register('recordName', WriteValue) {
                    value.set(gitProperties.metadata.build.user.name)
                    destination.set(layout.buildDirectory.file('name'))
                }
                tasks.register('recordEmail', WriteValue) {
                    value.set(gitProperties.metadata.build.user.email)
                    destination.set(layout.buildDirectory.file('email'))
                }
                tasks.register('consume', WriteValue) {
                    inputs.files(sourceSets.main.runtimeClasspath).withNormalizer(ClasspathNormalizer)
                    value.set(gitProperties.metadata.commit.id)
                    destination.set(layout.buildDirectory.file('revision'))
                }
            """.trimIndent())
            fun build() = runner("consume", "recordName", "recordEmail").build()
            build()
            val name = resolve("build/name")
            name.readText() shouldBe "First"
            val resource = resolve("build/resources/main/git.properties")
            val original = resource.readText()
            original shouldNotContain "git.build.user.name="

            git("config", "user.name", "Second")
            assertSoftly(build()) {
                assertConfigurationCacheReused(UP_TO_DATE)
                task(":processResources")?.outcome shouldBe UP_TO_DATE
                task(":consume")?.outcome shouldBe UP_TO_DATE
                task(":recordEmail")?.outcome shouldBe UP_TO_DATE
                task(":recordName")?.outcome shouldBe SUCCESS
            }
            name.readText() shouldBe "Second"

            resolve("build").deleteRecursively()
            git("config", "user.name", "Third")
            assertSoftly(build()) {
                assertConfigurationCacheReused(FROM_CACHE)
                task(":consume")?.outcome shouldBe FROM_CACHE
                task(":recordEmail")?.outcome shouldBe FROM_CACHE
                task(":recordName")?.outcome shouldBe SUCCESS
            }
            name.readText() shouldBe "Third"
            resource.readText() shouldBe original
        }
    }

    "resolving an excluded value during configuration tracks it as a configuration input" {
        withProject {
            initialCommit()
            configure("""
                gitProperties { excludeKeys.add('git.build.user.name') }
                println 'Configured for ' + gitProperties.metadata.build.user.name.get()
            """.trimIndent())
            git("config", "user.name", "First")
            runner(TASK).build().output shouldContain "Configured for First"
            runner(TASK).build().assertConfigurationCacheReused(UP_TO_DATE)

            git("config", "user.name", "Second")
            assertSoftly(runner(TASK).build()) {
                output shouldContain "Configured for Second"
                output shouldNotContain "Configuration cache entry reused"
                task(":$TASK")?.outcome shouldBe UP_TO_DATE
            }
        }
    }

    "tag patterns invalidate the file and closest tag consumer only when the selected tag changes" {
        withProject {
            initialCommit()
            git("tag", "--no-sign", "api/v1")
            git("tag", "--no-sign", "web/v2")
            configure("""
                gitProperties {
                    tagMatch.add(providers.environmentVariable('RELEASE_PATTERN'))
                    includeKeys.add('$CLOSEST_TAG')
                }
                $writeValueTask
                tasks.register('releaseTag', WriteValue) {
                    value.set(gitProperties.metadata.closestTag.name.orElse('untagged'))
                    destination.set(layout.buildDirectory.file('releaseTag'))
                }
            """.trimIndent())
            fun build(pattern: String) =
                runner(TASK, "releaseTag", environment = mapOf("RELEASE_PATTERN" to pattern)).build()

            val tag = resolve("build/releaseTag")
            build("api/*")
            tag.readText() shouldBe "api/v1"
            properties()[CLOSEST_TAG] shouldBe "api/v1"

            assertSoftly(build("api/v*")) {
                assertConfigurationCacheReused(UP_TO_DATE)
                task(":releaseTag")?.outcome shouldBe UP_TO_DATE
            }
            assertSoftly(build("web/*")) {
                assertConfigurationCacheReused(SUCCESS)
                task(":releaseTag")?.outcome shouldBe SUCCESS
            }
            tag.readText() shouldBe "web/v2"
            properties()[CLOSEST_TAG] shouldBe "web/v2"

            assertSoftly(build("api/*")) {
                assertConfigurationCacheReused(FROM_CACHE)
                task(":releaseTag")?.outcome shouldBe FROM_CACHE
            }
            tag.readText() shouldBe "api/v1"
            properties()[CLOSEST_TAG] shouldBe "api/v1"
        }
    }

    "commit and tag inputs invalidate their consumers independently" {
        withProject {
            val first = initialCommit()
            configure("""
                $writeValueTask
                tasks.register('releaseTag', WriteValue) {
                    value.set(gitProperties.metadata.closestTag.name.orElse('untagged'))
                    destination.set(layout.buildDirectory.file('releaseTag'))
                }
                tasks.register('revision', WriteValue) {
                    value.set(gitProperties.metadata.commit.id)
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

private val writeValueTask = """
    @CacheableTask
    abstract class WriteValue extends DefaultTask {
        @Input abstract Property<String> getValue()
        @OutputFile abstract RegularFileProperty getDestination()

        @TaskAction void write() {
            destination.get().asFile.text = value.get()
        }
    }
""".trimIndent()
