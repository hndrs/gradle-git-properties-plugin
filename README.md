<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/git-properties-dark.svg">
    <img src="docs/git-properties-light.svg" width="220" alt="Gradle Git Properties">
  </picture>
</p>

<p align="center"><strong>Git metadata for your Gradle builds.</strong></p>

<p align="center">
  <a href="https://plugins.gradle.org/plugin/io.hndrs.git-properties"><img src="https://img.shields.io/gradle-plugin-portal/v/io.hndrs.git-properties?style=flat&amp;logo=gradle&amp;logoColor=white&amp;label=Plugin%20Portal" alt="Gradle Plugin Portal"></a>
  <a href="https://github.com/hndrs/gradle-git-properties-plugin/actions/workflows/hndrs-gradle-check.yml"><img src="https://img.shields.io/github/actions/workflow/status/hndrs/gradle-git-properties-plugin/hndrs-gradle-check.yml?branch=main&amp;style=flat&amp;logo=githubactions&amp;logoColor=white&amp;label=CI" alt="CI"></a>
  <a href="https://sonarcloud.io/dashboard?id=hndrs_gradle-git-properties-plugin&amp;branch=main"><img src="https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fsonarcloud.io%2Fapi%2Fmeasures%2Fcomponent%3Fcomponent%3Dhndrs_gradle-git-properties-plugin%26metricKeys%3Dcoverage%26branch%3Dmain&amp;query=%24.component.measures%5B0%5D.value&amp;suffix=%25&amp;label=Coverage&amp;logo=sonar&amp;logoColor=white&amp;color=brightgreen" alt="Coverage"></a>
</p>

<p align="center">
  <a href="#quick-start">Quick start</a> ·
  <a href="#configuration">Configuration</a> ·
  <a href="#examples">Examples</a> ·
  <a href="docs/migration.md">Migration</a> ·
  <a href="CHANGELOG.md">Changelog</a>
</p>

Trace a running application back to its Git commit. Package [selected properties](#select-git-properties)
in your JAR or use [Gradle providers](#access-git-metadata-in-your-build) in other tasks.

| Version 2.0.0 | Support |
| --- | --- |
| [Gradle](.github/workflows/hndrs-gradle-check.yml) | 8.14.9+ |
| [Java](.github/workflows/hndrs-gradle-check.yml) | 17+ to run Gradle |
| [Configuration cache](#isolated-projects-and-configuration-cache) | ✅ |
| [Build cache](#gradle-caching) | ✅ |
| [Up-to-date checks](#try-the-sample) | ✅ |
| [Isolated Projects](#isolated-projects-and-configuration-cache) | ✅ |
| [Spring Boot packaging](src/TESTING.md#gradle-compatibility) | ✅ Tested with 4.2.1 on Gradle 9.9.4 |
| [CI branch detection](#branch-detection-on-ci) | 10 providers |

> **2.0.0 is unreleased.** [Try the sample](#try-the-sample) to use it locally.
> For the published version, see the [1.0.0 README](https://github.com/hndrs/gradle-git-properties-plugin/blob/v1.0.0/README.md).
> Upgrading an existing build? See the [migration guide](docs/migration.md).

## Quick start

Add the plugin to your application's `build.gradle.kts`.

```kotlin
plugins {
    java
    id("io.hndrs.git-properties") version "2.0.0"
}
```

In a checkout with at least one commit, run `./gradlew processResources` and open
`build/resources/main/git.properties`. Running `classes` or `jar` also generates the file.

To see the detected branch, its source and all property values, run
[`./gradlew -q gitPropertiesReport`](#inspect-git-metadata) locally.

## Configuration

Configure `gitProperties` in each project that needs Git metadata. By default,
the plugin includes all [available properties](#available-properties) in the main Java resources.

| Extension property | Default | Purpose |
| --- | --- | --- |
| [`dotGitDirectory`](#select-the-git-repository) | Gradle root's `.git` | Select the Git checkout. |
| [`branchName`](#branch-detection-on-ci) | Automatic | Override CI and local branch detection. |
| [`continueOnError`](#handle-git-read-failures) | `false` | Continue without the file if Git metadata cannot be read. |
| [`output`](#change-the-output-file) | `build/generated/resources/git/git.properties` | Choose where to generate the file. |
| [`includeKeys`](#select-git-properties) | Empty set | Select the keys to generate. An empty set includes all keys. |
| [`excludeKeys`](#select-git-properties) | Empty set | Omit these keys even if explicitly included. |
| [`commitIdAbbrevLength`](#select-git-properties) | `7` | Set the length of `git.commit.id.abbrev` from 2 to 40. |
| [`includeInResources`](#package-metadata-only-in-the-jar) | `true` | Let `processResources` copy the generated file. |

### Select Git properties

For a deployment report, select the branch and a 12-character commit ID.

```kotlin
gitProperties {
    includeKeys.addAll("git.branch", "git.commit.id.abbrev")
    commitIdAbbrevLength.set(12)
}
```

An abbreviated ID may match several commits. Its length affects neither the full ID nor `git.commit.id.describe`.

To keep the defaults and omit the build machine's hostname and Git user, use `excludeKeys`.

```kotlin
gitProperties {
    excludeKeys.addAll("git.build.host", "git.build.user.name", "git.build.user.email")
}
```

Use exact [property names](#available-properties). Unknown keys fail the build.
Excluding every selected key produces an empty file.

### Select the Git repository

All subprojects use the Gradle root's `.git` by default. The plugin never searches parent directories.
If the Git root is one level above the project, point to it explicitly.

```kotlin
gitProperties {
    dotGitDirectory.set(layout.projectDirectory.dir("../.git"))
}
```

For a subproject's own repository, use `layout.projectDirectory.dir(".git")`.
Linked worktrees and submodules with a `.git` file are supported.

### Change the output file

`processResources` automatically picks up the configured output. Keep the generated
file outside `build/resources/main` so the two tasks write to separate locations.

```kotlin
gitProperties {
    output.set(layout.buildDirectory.file("custom/git.properties"))
}
```

### Handle Git read failures

For source archives without Git history, allow the build to continue without metadata.

```kotlin
gitProperties {
    continueOnError.set(true)
}
```

With this setting, the plugin removes stale output after a failed read and leaves affected providers without a value.
Invalid keys and abbreviation lengths still fail the build.

## Examples

### Access Git metadata in your build

`gitProperties.metadata` exposes Git values as read-only Gradle providers. Pass them
directly to task inputs for publishing, deployment or reporting.

For example, you can include the abbreviated commit ID in a JAR filename such as `app-1.0-e2f8a7b.jar`.

```kotlin
tasks.jar {
    archiveClassifier.set(gitProperties.metadata.commit.idAbbrev)
}
```

Reading these providers requires neither the Java plugin nor
`generateGitProperties`. The `includeKeys` and `excludeKeys` filters apply only to the file.

<details>
<summary>Git metadata providers and types</summary>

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

For optional values, supply a fallback such as `gitProperties.metadata.closestTag.name.orElse("untagged")`.

</details>

### Package metadata only in the JAR

To keep Git metadata off the development and test classpaths, add it directly to the JAR.

```kotlin
gitProperties {
    includeInResources.set(false)
}

tasks.jar {
    from(tasks.named("generateGitProperties"))
}
```

Running `test` alone now skips Git generation.

### Read the commit from code

Read `git.properties` from the classpath. With JAR-only packaging, running from
Gradle returns `unknown` because the resource is only in the packaged JAR.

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

The file can include email addresses, commit messages, the remote URL and the build
machine's hostname. Review the keys before distributing a JAR.

<details>
<summary>Show all 17 properties</summary>

Missing and blank values are omitted. The build user comes from Git configuration,
while the commit user is the author.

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

</details>

## Tags and `git describe`

`git.tags` lists local tags pointing to HEAD in alphabetical order, separated by commas.
It is omitted if HEAD has no tags. Like `git describe --tags HEAD`, the following fields
use one annotated or lightweight tag on HEAD or an ancestor. Tags ahead of HEAD are ignored.

| `git.commit.id.describe` | `git.closest.tag.name` | `git.closest.tag.commit.count` |
| --- | --- | --- |
| `v1.0.0-rc1` | `v1.0.0-rc1` | `0` |
| `v1.0.0-rc1-3-ge2f8a7b` | `v1.0.0-rc1` | `3` |

The count is equivalent to `git rev-list <tag>..HEAD --count`. All three fields are absent
if no tag is reachable, as can happen in shallow clones. Fetch tags before building.
To skip tag lookups, exclude these three keys and `git.tags`.

## Branch detection on CI

For `git.branch` and `gitProperties.metadata.branch`, the plugin checks `branchName`, then CI,
then the local branch. On a detached HEAD with no branch information, it uses the commit ID.

On pull and merge requests, the plugin prefers the source branch when available.
The commit ID identifies the checkout, which may be a merge commit.

<details>
<summary>Supported CI providers and environment variables in priority order</summary>

The plugin skips blank values. With only the generic `CI` flag, it checks the GitHub variables.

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
| TeamCity | `TEAMCITY_BUILD_BRANCH` |
| Travis CI | `TRAVIS_PULL_REQUEST_BRANCH`, `TRAVIS_BRANCH` |

For Jenkins, the plugin removes `refs/remotes/` and then `origin/` from `GIT_BRANCH` when present.
Azure and CodeBuild refs such as `refs/heads/feature/login` become `feature/login`.
CodeBuild accepts `branch/` and `tag/` webhook triggers. For `CODEBUILD_SOURCE_VERSION`,
only explicit `refs/heads/` and `refs/tags/` values are used.

On [TeamCity](https://www.jetbrains.com/help/teamcity/predefined-build-parameters.html),
set the build parameter `env.TEAMCITY_BUILD_BRANCH` to `%teamcity.build.branch%`
to expose the branch to Gradle. The plugin ignores the `<default>` placeholder.

</details>

To override detection on another CI system, supply a branch name. Missing or blank
values fall back to automatic detection.

```kotlin
gitProperties {
    branchName.set(providers.environmentVariable("MY_CI_BRANCH"))
}
```

## Inspect Git metadata

Run `./gradlew -q gitPropertiesReport` to inspect the checkout without generating a file.

```text
Repository
  Branch                  feature/login
  Source                  GitHub Actions (GITHUB_HEAD_REF)
  Commit                  b8e34c8
  Closest tag             v1.0.0
  Commits since tag       26
```

The report shows included and excluded keys, marking absent values as `[missing]`
and failed lookups as `[unavailable]`. Use `--debug` for failure details.

**Check who can read your CI logs.** Even excluded values are printed, including email
addresses, commit messages, the hostname and the sanitised remote URL.

## Gradle caching

Gradle can restore `git.properties` across checkouts when the selected metadata matches.
[Choose only the keys you need](#select-git-properties) to improve cache reuse.

| Property | What can change at the same commit |
| --- | --- |
| `git.build.host` | The CI runner's hostname |
| `git.build.user.name`, `git.build.user.email` | The runner's Git configuration |
| `git.branch` | The branch checked out or reported by CI |
| `git.remote.origin.url` | The URL used to clone the repository |
| [Tag properties](#tags-and-git-describe) | Local tags and available history |

For example, if you exclude `git.build.host`, a hostname change alone leaves the
`generateGitProperties` cache key unchanged. A task that uses `gitProperties.metadata.build.host`
as an input still tracks the hostname.

### Isolated Projects and configuration cache

Gradle can reuse the configuration across commits. Pass [providers](#access-git-metadata-in-your-build)
directly to task inputs. Calling `.get()` during configuration or using metadata in output
filenames can invalidate the configuration cache when values change.

For [Isolated Projects](https://docs.gradle.org/current/userguide/isolated_projects.html),
apply the plugin in each relevant subproject. Use `--isolated-projects` on Gradle 9.7 or later
and `-Dorg.gradle.unsafe.isolated-projects=true` on earlier supported versions.

### Build cache and runtime classpaths

Changes to `git.properties` can cause `test` to run again. If no task relies on this resource
on its runtime classpath, enable [runtime classpath normalisation](https://docs.gradle.org/current/userguide/build_cache_concepts.html#normalization)
in the consuming project.

```kotlin
normalization {
    runtimeClasspath {
        ignore("git.properties")
    }
}
```

This affects every runtime classpath input in the project. The JAR still contains the current metadata.

## Try the sample

The [sample](example/build.gradle.kts) loads the plugin from this checkout. Run these commands from the repository root.

```bash
cd example
./gradlew processResources --configuration-cache --build-cache
cat build/resources/main/git.properties
```

Compare `git.commit.id` with `git rev-parse HEAD`. Run the same Gradle command
again without changing the checkout to see `generateGitProperties` stay up to date.

<details>
<summary>Troubleshooting</summary>

| Symptom | What to check |
| --- | --- |
| Gradle cannot find `gitProperties` | The extension requires version 2.0.0 or later. See the [1.0.0 instructions](https://github.com/hndrs/gradle-git-properties-plugin/blob/v1.0.0/README.md) for task configuration. |
| Git metadata cannot be read | Check that the repository has a commit and the [Git directory](#select-the-git-repository) points to the right checkout. |
| `processResources` reports a duplicate | Remove any extra copy of `git.properties` from `src/main/resources` or custom copy tasks. |
| The closest tag is missing | Fetch the tag and enough history to reach it from HEAD. A shallow clone may lack either. |

</details>
