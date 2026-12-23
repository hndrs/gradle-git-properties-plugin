# Migrating from 1.0.0 to 2.0.0

Upgrade to Gradle 8.14.9 or later and run it on Java 17 or later.
Set the version of `io.hndrs.git-properties` to `2.0.0`.

## Check how you read the file

The resource stays at the root of the JAR. The generator now writes to
`build/generated/resources/git/git.properties`. In Java projects, `processResources`
copies it to `build/resources/main/git.properties`. Both paths follow your build directory.

| Your build | What to do |
| --- | --- |
| Runs `classes`, `jar` or `build` with the Java plugin | Keep the same command. Gradle generates and copies the resource automatically. |
| Runs `generateGitProperties` and reads `build/resources/main/git.properties` | Run `processResources` to keep that path, or read the generated file directly. |
| Copies the generated file into main resources manually | Remove the extra copy. Two inputs named `git.properties` can cause a duplicate resource error. |
| Sets `output` inside `build/resources/main` | Remove the override or choose a separate directory so each task owns its output. |
| Generates metadata without the Java plugin | Run `generateGitProperties` directly or wire its output into the task that needs it. |

To use the file in another task, pass the task provider so Gradle infers the dependency.

```kotlin
tasks.register<Copy>("collectGitProperties") {
    from(tasks.named("generateGitProperties"))
    into(layout.buildDirectory.dir("metadata"))
}
```

## Configure the extension

Move settings from `tasks.generateGitProperties` to the [extension](../README.md#configuration).
Keep only the overrides you need.

```kotlin
gitProperties {
    dotGitDirectory.set(layout.projectDirectory.dir("../.git"))
    branchName.set(providers.environmentVariable("RELEASE_BRANCH"))
    continueOnError.set(true)
    output.set(layout.buildDirectory.file("custom/git.properties"))
}
```

- Replace `--continue-on-error` with `continueOnError.set(true)`. A failed Git read now removes
  stale output and leaves affected metadata providers without a value.
- Remove imports of the internal `GenerateGitPropertiesTask`. Use `tasks.named("generateGitProperties")`
  and a `Copy` task for each extra destination.
- Subprojects share the Gradle root's checkout by default. For different settings, configure
  each subproject separately and [select its repository](../README.md#select-the-git-repository) if needed.

### Supply a branch from the command line

Replace the removed `--branch-name` option with a Gradle project property.

```kotlin
gitProperties {
    branchName.set(providers.gradleProperty("gitBranch"))
}
```

```bash
./gradlew generateGitProperties -PgitBranch=feature/login
```

Without `-PgitBranch`, [automatic branch detection](../README.md#branch-detection-on-ci) applies.

## Replace direct imports of implementation classes

Replace imports from `io.hndrs.gradle.plugin.git.properties.data` with
[metadata providers](../README.md#access-git-metadata-in-your-build) such as `gitProperties.metadata.commit.id`.

If you used `PropertiesFileWriter` or `String.escapeLF()`, use `generateGitProperties`
to write and escape the selected values.

## Review what you publish

The default file can now contain [tag names, a tag-based identifier and a commit count](../README.md#available-properties).
CI branch detection also covers more providers. If consumers expect an exact set
of fields, [select those keys](../README.md#select-git-properties) before publishing.

Gradle now tracks the generated content instead of the files inside `.git`.
Tags and build users can change even at the same commit.

[Configuration](../README.md#configuration) · [Changelog](../CHANGELOG.md) · [README](../README.md)
