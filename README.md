<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/git-properties-dark.svg">
    <img src="docs/git-properties-light.svg" width="220" alt="Gradle Git Properties">
  </picture>
</p>

<p align="center"><strong>Git metadata for your Gradle builds.</strong></p>

<p align="center">
  <a href="https://plugins.gradle.org/plugin/io.hndrs.git-properties">Plugin Portal</a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="#configuration">Configuration</a> ·
  <a href="#examples">Examples</a> ·
  <a href="docs/migration.md">Migration</a> ·
  <a href="CHANGELOG.md">Changelog</a>
</p>

Trace each build back to its Git commit. Generate `git.properties` for your application
or use Git metadata directly in Gradle tasks.

- [Choose which properties to publish](#select-git-properties) and [decide when to include them](#choose-when-to-include-git-metadata).
- [Wire Git metadata directly into task inputs](#use-git-metadata-in-gradle-tasks) with lazy, typed providers.
- [Find the closest tag](#git-tags) and count the commits since that release.
- [Detect branches on 10 CI platforms](#branch-detection-on-ci), even with a detached HEAD.
- [Reuse Gradle’s configuration and build caches](#gradle-caching) and build with Isolated Projects.
- Access the packaged metadata through Spring Boot’s `GitProperties` bean.

> Upgrading from 1.0.0? See the [migration guide](docs/migration.md).

## Quick start

Use Gradle 8.14.9 or later running on Java 17 or later.

For a Java application, add the plugin to `build.gradle.kts`.

```kotlin
plugins {
    java
    id("io.hndrs.git-properties") version "2.0.0"
}
```

From a Git checkout with at least one commit, process the resources and inspect the file.

```bash
./gradlew processResources
cat build/resources/main/git.properties
```

This excerpt shows the output for this repository’s `v1.0.0` commit.

```properties
git.branch=main
git.commit.id=b6fca1710bdd20cd7998ad1f865a71960a8f9b47
git.commit.id.abbrev=b6fca17
git.commit.time=2023-05-27T11:41:02Z
git.tags=v1.0.0
```

By default, the plugin writes all [available properties](#available-properties). These can include
email addresses, commit messages, the remote URL and the build machine’s hostname.
[Select the properties you want to share](#select-git-properties) before distributing a JAR.

In Java projects, `processResources` copies the generated file into the main resources.
Running `classes` or `jar` includes both steps automatically.

Without the Java plugin, omit `java` and run `./gradlew generateGitProperties` to write
`build/generated/resources/git/git.properties`, or use the [Provider API](#use-git-metadata-in-gradle-tasks).

To try the plugin in this repository, [run the sample project](#try-the-sample).

## Configuration

Configure `gitProperties` in each project that needs Git metadata.

| Extension property | Default | Purpose |
| --- | --- | --- |
| [`dotGitDirectory`](#select-the-git-repository) | Gradle root's `.git` | Select the Git checkout. |
| [`branchName`](#branch-detection-on-ci) | Automatic | Override CI and local branch detection. |
| [`continueOnError`](#handle-git-read-failures) | `false` | Continue without the file if Git metadata cannot be read. |
| [`output`](#change-the-output-file) | `build/generated/resources/git/git.properties` | Choose where to generate the file. |
| [`includeKeys`](#select-git-properties) | Empty set | Select the keys to generate. An empty set includes all keys. |
| [`excludeKeys`](#select-git-properties) | Empty set | Omit these keys even if explicitly included. |
| [`commitIdAbbrevLength`](#abbreviated-commit-id) | `7` | Set the length of `git.commit.id.abbrev` from 2 to 40. |
| [`includeInResources`](#choose-when-to-include-git-metadata) | `true` | Let `processResources` copy the generated file. |

### Select Git properties

For a deployment report, select the branch and a 12-character commit ID.

```kotlin
gitProperties {
    includeKeys.addAll("git.branch", "git.commit.id.abbrev")
    commitIdAbbrevLength.set(12)
}
```

The packaged file then contains just two lines.

```properties
git.branch=main
git.commit.id.abbrev=e2f8a7bb7203
```

To keep the defaults and omit the build machine's hostname and Git user, use `excludeKeys`.

```kotlin
gitProperties {
    excludeKeys.addAll("git.build.host", "git.build.user.name", "git.build.user.email")
}
```

Use exact property names. An empty `includeKeys` selects all properties. Exclusions take
precedence, and excluding every selected key produces an empty file. Unknown keys fail the build.

For advice on which values to include in CI, see [Choosing cache-friendly inputs](#choosing-cache-friendly-inputs).

### Abbreviated commit ID

`git.commit.id.abbrev` defaults to the first seven characters of the commit ID.
Set `commitIdAbbrevLength` to a value from 2 to 40. The prefix may match more than
one commit. The full ID and `git.commit.id.describe` stay unchanged.

### Select the Git repository

By default, all subprojects use the Gradle root project's `.git`. The plugin does not search
parent directories or automatically switch to a subproject's own repository.

If your Gradle build starts one directory below the Git root, set the path explicitly
in that build's `build.gradle.kts`.

```kotlin
gitProperties {
    dotGitDirectory.set(layout.projectDirectory.dir("../.git"))
}
```

For a subproject with its own repository, use `layout.projectDirectory.dir(".git")` in the
subproject's build script. A `.git` file pointing to a linked worktree or submodule also works.

### Change the output file

`processResources` automatically picks up the configured output. Keep the generated
file outside `build/resources/main` so the two tasks write to separate locations.

```kotlin
gitProperties {
    output.set(layout.buildDirectory.file("custom/git.properties"))
}
```

### Handle Git read failures

A Git read failure stops the build by default. If you also build from source archives
without a `.git` directory, you can allow the build to continue without Git metadata.

```kotlin
gitProperties {
    continueOnError.set(true)
}
```

The plugin removes any stale output when a read fails. Invalid property names and
abbreviation lengths still fail the build. For a single run, use
`./gradlew generateGitProperties --continue-on-error`.

## Examples

### Use Git metadata in Gradle tasks

Include the abbreviated commit ID in the JAR filename, for example `app-1.0-e2f8a7b.jar`.

```kotlin
tasks.jar {
    archiveClassifier.set(gitProperties.metadata.commit.idAbbrev)
}
```

Each value under `gitProperties.metadata` is a read-only Gradle `Provider`.
Reading a value does not run `generateGitProperties`.

| Path under `gitProperties.metadata` | Provided type |
| --- | --- |
| `branch`, `remote.originUrl` | `String` |
| `commit.id`, `commit.idAbbrev`, `commit.idDescribe` | `String` |
| `commit.message.short`, `commit.message.full` | `String` |
| `commit.user.name`, `commit.user.email` | `String` |
| `commit.time` | `java.time.Instant` |
| `commit.signed` | `Boolean` |
| `tags` | `List<String>` |
| `closestTag.name` | `String` |
| `closestTag.commitCount` | `Int` |
| `build.host`, `build.user.name`, `build.user.email` | `String` |

Use `gitProperties.metadata.closestTag.name.orElse("untagged")` to supply a fallback
when no tag is reachable. With `continueOnError` enabled, a failed Git read also
leaves the affected providers without a value.

Providers use the extension's repository, branch and abbreviation settings.
`includeKeys`, `excludeKeys` and overrides on the generation task only affect the file.

### Choose when to include Git metadata

By default, `processResources` puts `git.properties` on the main and test classpaths.

#### Include metadata only in CI

If your CI sets `CI=true`, use that flag to skip generation locally. Local tests can
then reuse cached results when only Git metadata changes. In CI, both tests and
packaged applications can read `git.properties`.

```kotlin
gitProperties {
    includeInResources.set(providers.environmentVariable("CI").map { it.toBoolean() }.orElse(false))
}
```

#### Include metadata only in the packaged application

To keep Git metadata off the test classpath even in CI, add the file directly to
the JAR. Running `test` alone skips generation.

```kotlin
gitProperties {
    includeInResources.set(false)
}

tasks.jar {
    from(tasks.named("generateGitProperties"))
}
```

For a Spring Boot executable JAR, replace `tasks.jar` with `tasks.bootJar` and put
the file in `BOOT-INF/classes`. This works alongside `springBoot { buildInfo() }`.

```kotlin
tasks.bootJar {
    from(tasks.named("generateGitProperties")) {
        into("BOOT-INF/classes")
    }
}
```

### Read the commit from code

To find the exact commit behind a running application, load `git.properties`
from the classpath. This Kotlin example returns `"unknown"` if the resource
or commit ID is missing.

```kotlin
import java.util.Properties

object BuildInfo {
    fun commit(): String {
        val git = Properties()
        BuildInfo::class.java.getResourceAsStream("/git.properties")?.use { git.load(it) }
        return git.getProperty("git.commit.id", "unknown")
    }
}
```

## Available properties

This example shows all 17 supported keys. The plugin omits missing and blank values.

- `git.build.user.*` comes from the build machine’s Git configuration.
- `git.commit.user.*` identifies the author. `git.commit.time` records the committer’s timestamp in UTC.
- `git.commit.signed` indicates whether a signature is present. The plugin does not verify it.
- `git.remote.origin.url` omits HTTP(S) credentials, query strings and fragments.
  SSH usernames and repository paths may still be visible.

```properties
git.branch=main
git.build.host=build-01
git.build.user.email=john@example.org
git.build.user.name=John Smith
git.closest.tag.commit.count=0
git.closest.tag.name=release/v1
git.commit.id=e2f8a7bb72036e7a7a03ba243ca0414914cdfa82
git.commit.id.abbrev=e2f8a7b
git.commit.id.describe=release/v1
git.commit.message.full=Prepare release\n\nUpdate the changelog.
git.commit.message.short=Prepare release
git.commit.signed=true
git.commit.time=2023-05-24T21:42:38Z
git.commit.user.email=john@example.org
git.commit.user.name=John Smith
git.remote.origin.url=git@github.com:hndrs/gradle-git-properties-plugin.git
git.tags=release/v1,stable
```

## Git tags

The plugin considers annotated and lightweight tags on HEAD or its ancestors in the local checkout.

| Property | At `v1.0.0` | Three commits later |
| --- | --- | --- |
| `git.tags` | `v1.0.0` | Omitted |
| `git.commit.id.describe` | `v1.0.0` | `v1.0.0-3-g04fcc44` |
| `git.closest.tag.name` | `v1.0.0` | `v1.0.0` |
| `git.closest.tag.commit.count` | `0` | `3` |

`git.tags` lists all tags on HEAD in alphabetical order. When several tags point to the
same commit, JGit may select a different tag from native Git. The count includes commits
reachable from HEAD but not from the selected tag.

If no tag is reachable, as can happen in shallow CI checkouts, the plugin omits all four properties.

## Branch detection on CI

CI runners often check out a commit with a detached HEAD. To populate `git.branch`, the plugin
first checks for a non-blank branch override, then looks for a ref from the active CI provider.
If neither is available, it uses the local Git branch or the commit ID on a detached HEAD.

If only the generic `CI` flag is present, the plugin also checks the GitHub variables.
For each provider, the plugin checks these variables from left to right and skips blank values.

| CI provider | Branch or tag variables in priority order |
| --- | --- |
| AWS CodeBuild | `CODEBUILD_WEBHOOK_HEAD_REF`, `CODEBUILD_WEBHOOK_TRIGGER`, `CODEBUILD_SOURCE_VERSION` |
| Azure Pipelines | `SYSTEM_PULLREQUEST_SOURCEBRANCH`, `BUILD_SOURCEBRANCH` |
| Bamboo | `bamboo_repository_pr_sourceBranch`, `bamboo_planRepository_branch`, `bamboo_planRepository_branchName`, `BAMBOO_PLANREPOSITORY_BRANCH` |
| Bitbucket Pipelines | `BITBUCKET_BRANCH`, `BITBUCKET_TAG` |
| CircleCI | `CIRCLE_BRANCH`, `CIRCLE_TAG` |
| GitHub Actions | `GITHUB_HEAD_REF`, `GITHUB_REF_NAME` |
| GitLab CI | `CI_MERGE_REQUEST_SOURCE_BRANCH_NAME`, `CI_COMMIT_REF_NAME` |
| Jenkins | `CHANGE_BRANCH`, `BRANCH_NAME`, `GIT_LOCAL_BRANCH`, `GIT_BRANCH` |
| TeamCity | `TEAMCITY_BUILD_BRANCH`, `teamcity.build.branch` |
| Travis CI | `TRAVIS_PULL_REQUEST_BRANCH`, `TRAVIS_BRANCH` |

For pull and merge requests, the plugin prefers the source branch when available.
The commit ID reflects the actual checkout, which may be a merge commit.

For Jenkins, the plugin removes `refs/remotes/` and then `origin/` from `GIT_BRANCH` when present.
Azure and CodeBuild refs such as `refs/heads/feature/login` become `feature/login`.
CodeBuild accepts `branch/` and `tag/` webhook triggers. For `CODEBUILD_SOURCE_VERSION`,
only explicit `refs/heads/` and `refs/tags/` values are used.

On [TeamCity](https://www.jetbrains.com/help/teamcity/predefined-build-parameters.html),
set the build parameter `env.TEAMCITY_BUILD_BRANCH` to `%teamcity.build.branch%`
to expose the branch to Gradle. The plugin ignores the `<default>` placeholder.

To supply a branch from another CI system, use a Gradle provider. When the variable
is missing or blank, automatic detection still applies.

```kotlin
gitProperties {
    branchName.set(providers.environmentVariable("RELEASE_BRANCH"))
}
```

For a single run, `--branch-name` takes precedence over `gitProperties.branchName`.

```bash
./gradlew generateGitProperties --branch-name="feature/login"
```

## Gradle caching

### Choosing cache-friendly inputs

Two CI runners can build the same commit and produce different `git.properties` files.
For better build cache reuse, [select only the properties you need](#select-git-properties).
The commit ID stays the same across checkouts, but other values can vary.

| Property | What can change at the same commit |
| --- | --- |
| `git.build.host` | The CI runner's hostname |
| `git.build.user.name`, `git.build.user.email` | The runner's Git configuration |
| `git.branch` | The branch checked out or reported by CI |
| `git.remote.origin.url` | The URL used to clone the repository |
| `git.tags` | The tags pointing to the commit in the local checkout |
| `git.commit.id.describe`, `git.closest.tag.name`, `git.closest.tag.commit.count` | Fetching tags or more history can change which tag is closest and the commit count |

For example, if you exclude `git.build.host`, a hostname change alone leaves the
`generateGitProperties` cache key unchanged. A task that uses `gitProperties.metadata.build.host`
as an input still tracks the hostname.

Pass providers directly to task inputs, as in the [JAR filename example](#use-git-metadata-in-gradle-tasks).
Calling `.get()` during configuration makes the value a configuration input. When it changes,
Gradle may need to configure the build again.

### Isolated Projects and configuration cache

The plugin supports [Isolated Projects](https://docs.gradle.org/current/userguide/isolated_projects.html)
and the configuration cache. Apply the plugin in each subproject that needs Git metadata.
Subprojects can share the root checkout while using different settings and output directories.

On Gradle 9.7 or later, run `./gradlew processResources --isolated-projects --build-cache`.
On earlier supported versions, replace `--isolated-projects` with
`-Dorg.gradle.unsafe.isolated-projects=true`.

Gradle can reuse the configuration after a commit. The plugin reads Git metadata when Gradle
checks the task inputs, so the generated resource still reflects the current checkout.

### Build cache and runtime classpaths

The build cache stores the generated file. Gradle can restore it when the selected
metadata matches an earlier build, even in a different checkout. A change to
`git.properties` can also cause tasks such as `test` to run again. If those tasks never rely on
Git metadata, add [runtime classpath normalisation](https://docs.gradle.org/current/userguide/build_cache_concepts.html#normalization)
to the consuming project's `build.gradle.kts`.

```kotlin
normalization {
    runtimeClasspath {
        ignore("git.properties")
    }
}
```

This applies to all runtime classpath inputs in that project. The JAR still contains the current
metadata. Leave normalisation disabled if a task uses these properties to determine its result.

## Compatibility

| Version 2.0.0 | Support |
| --- | --- |
| Gradle | 8.14.9 or later |
| Java | 17 or later to run Gradle |
| Spring Boot | Tested with 4.2.1 on Gradle 9.9.4 |
| Configuration cache | Reuse the configured build across commits |
| Build cache | Restore generated files when selected metadata matches |
| Isolated Projects | Use separate settings and outputs in parallel subprojects |

The [CI matrix](.github/workflows/hndrs-gradle-check.yml) tests Gradle 8.14.9 and
9.0.0 on Java 17 and 21, plus the [wrapper](gradle/wrapper/gradle-wrapper.properties)
on Java 17, 21 and 25. See [cache behaviour](#isolated-projects-and-configuration-cache)
and [how to run the tests](src/TESTING.md).

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Gradle cannot find `gitProperties` | The extension requires version 2.0.0 or later. See the [1.0.0 instructions](https://github.com/hndrs/gradle-git-properties-plugin/blob/v1.0.0/README.md) for task configuration. |
| Git metadata cannot be read | Check that the repository has a commit and the [Git directory](#select-the-git-repository) points to the right checkout. |
| `processResources` reports a duplicate | Remove any extra copy of `git.properties` from `src/main/resources` or custom copy tasks. |
| The closest tag is missing | Fetch the tag and enough history to reach it from HEAD. A shallow clone may lack either. |

## Try the sample

The [example project](example/build.gradle.kts) loads the plugin directly from this
repository. From the repository root, run the following commands to try 2.0.0
without publishing it.

```bash
cd example
./gradlew processResources --configuration-cache --build-cache
cat build/resources/main/git.properties
```

Compare `git.commit.id` with `git rev-parse HEAD`. Run the same Gradle command
again without changing the checkout to see `generateGitProperties` stay up to date.
