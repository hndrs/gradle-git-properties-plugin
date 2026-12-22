# Migrating from 1.0.0 to 2.0.0

Version 2.0.0 raises the minimum Gradle version to 8.14.9 and changes the default
output path of `generateGitProperties`. Upgrade the Gradle wrapper first and run
Gradle on Java 17 or later. Keep the plugin ID `io.hndrs.git-properties` and
change its version to `2.0.0`.

## Check how you read the file

If your Java application reads `git.properties` from the classpath, keep that code.
The resource stays at the root of the JAR. Scripts that read the generated file
directly may need to change.

| Your build | What to do |
| --- | --- |
| Runs `classes`, `jar` or `build` with the Java plugin | Keep the same command. Gradle generates and copies the resource automatically. |
| Runs `generateGitProperties` and reads `build/resources/main/git.properties` | Run `processResources` to keep that path, or read the task output shown below. |
| Copies the generated file into main resources manually | Remove the extra copy. Two inputs named `git.properties` can cause a duplicate resource error. |
| Sets `output` inside `build/resources/main` | Remove the override or choose a separate directory so each task owns its output. |
| Generates metadata without the Java plugin | Run `generateGitProperties` directly or wire its output into the task that needs it. |

In 1.0.0, `classes` depended directly on `generateGitProperties`. The generator and
`processResources` could write to the same directory. Now the generator writes to
`build/generated/resources/git/git.properties`, and `processResources` copies it to
`build/resources/main/git.properties`. Both paths follow the project's build directory.

If another task needs the generated file, pass the output provider so Gradle can infer
the dependency. This example in `build.gradle.kts` collects the file in `build/metadata`.

```kotlin
import io.hndrs.gradle.plugin.git.properties.GenerateGitPropertiesTask

val gitFile = tasks.named<GenerateGitPropertiesTask>("generateGitProperties")
    .flatMap { it.output }

tasks.register<Copy>("collectGitProperties") {
    from(gitFile)
    into(layout.buildDirectory.dir("metadata"))
}
```

## Check repository settings

Existing task settings still work and take precedence over the new
[`gitProperties` extension](configuration.md). By default each subproject reads
`.git` from the Gradle root and writes to its own build directory. If the Git root
is elsewhere, [select it explicitly](configuration.md#select-the-git-repository).

If a Git read fails with `continueOnError` enabled, the generator removes stale
output. Make sure the application can start without the resource in that case.

## Review what you publish

The default file can now contain tag names, a commit description and a commit count.
CI branch detection also covers more providers. If consumers expect an exact set
of fields, [select those keys](configuration.md#select-properties) before publishing.

Gradle now tracks the rendered metadata as the task input. A change to Git's internal
files alone can leave generation up to date. A tag change or a different build user
can change the output even when the commit stays the same.

[Configuration](configuration.md) · [Changelog](../CHANGELOG.md) · [README](../README.md)
