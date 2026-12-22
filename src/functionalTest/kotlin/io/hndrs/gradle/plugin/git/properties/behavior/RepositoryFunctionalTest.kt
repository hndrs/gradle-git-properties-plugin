package io.hndrs.gradle.plugin.git.properties.behavior

import io.hndrs.gradle.plugin.git.properties.TASK
import io.hndrs.gradle.plugin.git.properties.commitChange
import io.hndrs.gradle.plugin.git.properties.configure
import io.hndrs.gradle.plugin.git.properties.git
import io.hndrs.gradle.plugin.git.properties.initialCommit
import io.hndrs.gradle.plugin.git.properties.properties
import io.hndrs.gradle.plugin.git.properties.repository
import io.hndrs.gradle.plugin.git.properties.runner
import io.hndrs.gradle.plugin.git.properties.withProject
import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class RepositoryFunctionalTest : StringSpec({
    "an independent build uses a parent repository only when explicitly selected" {
        withProject {
            val parent = initialCommit()
            val app = resolve("app").apply { mkdirs() }
            resolve("settings.gradle").copyTo(app.resolve("settings.gradle"))
            app.configure()
            app.runner(TASK).buildAndFail().output shouldContain "Cannot read Git metadata"

            app.configure("gitProperties { dotGitDirectory.set(layout.projectDirectory.dir('../.git')) }")
            app.runner(TASK).build()
            app.properties()["git.commit.id"] shouldBe parent.name
        }
    }

    "a linked worktree reports its own branch and commit" {
        withProject {
            val other = resolve("other")
            initialCommit()
            git("worktree", "add", "-b", "feature", other.absolutePath)
            other.git("commit", "--allow-empty", "-m", "worktree")
            configure("""
                generateGitProperties.dotGitDirectory.set(layout.projectDirectory.dir('other/.git'))
                gitProperties { dotGitDirectory.set(layout.projectDirectory.dir('.git')) }
            """.trimIndent())
            runner(TASK).build()
            assertSoftly(properties()) {
                this["git.branch"] shouldBe "feature"
                this["git.commit.id"] shouldBe other.git("rev-parse", "HEAD")
            }
        }
    }

    "a submodule resolves the git directory relative to its pointer file" {
        withProject {
            val source = resolve("source")
            val commit = source.initialCommit()
            initialCommit()
            git("-c", "protocol.file.allow=always", "submodule", "add", source.absolutePath, "module")
            configure("gitProperties { dotGitDirectory.set(layout.projectDirectory.dir('module/.git')) }")
            runner(TASK).build()
            properties()["git.commit.id"] shouldBe commit.name
        }
    }

    "a detached lightweight tag in a shallow clone is read without history" {
        withProject {
            val source = resolve("source")
            val commit = source.repository().use {
                it.commitChange()
                it.commitChange()
            }
            source.git("tag", "--no-sign", "v1")
            git("clone", "--depth=1", "--branch=v1", source.toPath().toUri().toString(), "shallow")
            configure("generateGitProperties.dotGitDirectory.set(layout.projectDirectory.dir('shallow/.git'))")
            runner(TASK).build()
            assertSoftly(properties()) {
                this["git.commit.id"] shouldBe commit.name
                this["git.branch"] shouldBe commit.name
                this["git.commit.signed"] shouldBe "false"
                this["git.commit.id.describe"] shouldBe "v1"
                this["git.tags"] shouldBe "v1"
            }
        }
    }
})
