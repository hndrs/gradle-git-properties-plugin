[![Maven metadata URL](https://img.shields.io/maven-metadata/v?color=green&label=GRADLE%20PLUGIN&metadataUrl=https%3A%2F%2Fplugins.gradle.org%2Fm2%2Fio%2Fhndrs%2Fgit-properties%2Fio.hndrs.git-properties.gradle.plugin%2Fmaven-metadata.xml&style=for-the-badge)](https://plugins.gradle.org/plugin/io.hndrs.git-properties)
[![Coverage](https://img.shields.io/sonar/coverage/hndrs_gradle-git-properties-plugin?server=https%3A%2F%2Fsonarcloud.io&style=for-the-badge)](https://sonarcloud.io/dashboard?id=hndrs_gradle-git-properties-plugin)
[![Supported Java Version](https://img.shields.io/badge/Supported%20Java%20Version-17%2B-informational?style=for-the-badge)]()
[![Sponsor](https://img.shields.io/static/v1?logo=GitHub&label=Sponsor&message=%E2%9D%A4&color=ff69b4&style=for-the-badge)](https://github.com/sponsors/marvinschramm)

# Gradle Git Properties

This is a simple gradle plugin that can generate git properties via a `generateGitProperties` task.
If you ask yourself "Why? there is already plugins out there that do this.". You are right!

I built this plugin to support Gradle's [configuration cache](https://docs.gradle.org/current/userguide/configuration_cache.html).
If you don`t need this functionality, you might choose a more mature plugin.

### Using the Plugin

The next release requires **Gradle 8.14.9 or later** and **Java 17 or later**.

Add the following dependency to your plugin block

```kotlin
plugins {
    id("io.hndrs.git-properties") version "1.0.0"
}
```

### Generating Git properties

Run `./gradlew generateGitProperties` to write `build/generated/resources/git/git.properties`.
With the Java plugin, `processResources` copies the file to `build/resources/main/git.properties`
and includes it in the application JAR. Keep the generated output outside the `processResources`
destination. A second `git.properties` in `src/main/resources` causes a duplicate resource error
under Gradle's default configuration.

If you previously ran `generateGitProperties` alone and read `build/resources/main/git.properties`,
run `processResources` instead or read the task's `output` property.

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

### Select properties

By default, the plugin writes all [available properties](#available-properties). Use `includeKeys`
to generate only the properties your application needs.

```kotlin
gitProperties {
    includeKeys.addAll("git.branch", "git.commit.id.abbrev")
}
```

To keep the defaults and omit the build machine's hostname and Git user, use `excludeKeys`.

```kotlin
gitProperties {
    excludeKeys.addAll("git.build.host", "git.build.user.name", "git.build.user.email")
}
```

Use exact property names. An empty `includeKeys` selects all properties. Exclusions take
precedence, and excluding every selected key produces an empty file. Unknown keys fail the build.

Changes to excluded values leave the task's cache key unchanged. For consistent output across
checkouts of the same commit, select stable values such as `git.commit.id`. The branch, remote
URL and available tags can vary between checkouts.

### Abbreviated commit ID

By default, `git.commit.id.abbrev` contains the first seven characters of the commit ID.
Set `commitIdAbbrevLength` to a value from 2 to 40 to choose a different prefix length.

```kotlin
gitProperties {
    commitIdAbbrevLength.set(12)
}
```

The prefix has a fixed length and may match more than one commit. This setting leaves
`git.commit.id` and `git.commit.id.describe` unchanged.

### Tags and commit descriptions

These properties use annotated and lightweight tags available in the local checkout.

- `git.tags` lists all tags pointing to HEAD in alphabetical order, separated by commas.
  The plugin omits it when HEAD has no tags.
- `git.commit.id.describe` uses one reachable tag, like `git describe --tags HEAD`.
  Uncommitted changes do not affect the description.
- `git.closest.tag.name` gives the tag JGit selected for that description.
- `git.closest.tag.commit.count` counts commits reachable from HEAD but outside the
  tag's history, like `git rev-list <tag>..HEAD --count`.

To find the closest tag, JGit considers only tags on HEAD or its ancestors. It follows parent links
from HEAD. For example, if `v1.0.0-rc1` is three commits behind HEAD and `v1.0.0` is
one commit ahead, JGit selects `v1.0.0-rc1` and reports a count of `3`.

| `git.commit.id.describe` | `git.closest.tag.name` | `git.closest.tag.commit.count` |
| --- | --- | --- |
| `v1.0.0-rc1` | `v1.0.0-rc1` | `0` |
| `v1.0.0-rc1-3-ge2f8a7b` | `v1.0.0-rc1` | `3` |

The plugin omits all three fields when no tag is reachable, which can happen in shallow CI checkouts.
Adding, moving or removing a tag can change the output even when the commit stays the same.
For consistent results, finish fetching or updating tags before running the build.

To skip tag lookups, exclude all four properties.

```kotlin
gitProperties {
    excludeKeys.addAll("git.tags", "git.commit.id.describe", "git.closest.tag.name", "git.closest.tag.commit.count")
}
```

### Include Git metadata only in a Spring Boot JAR

`gitProperties.includeInResources` defaults to `true`. Set it to `false` to keep Git metadata
off the main runtime and test classpaths. The `generateGitProperties` task stays available
for direct use or as an input to a packaging task.

In a Spring Boot project, configure `bootJar` directly in `build.gradle.kts`.

```kotlin
import org.springframework.boot.gradle.tasks.bundling.BootJar

gitProperties {
    includeInResources.set(false)
}

tasks.named<BootJar>("bootJar") {
    from(tasks.named("generateGitProperties")) {
        into("BOOT-INF/classes")
    }
}
```

With this configuration, `test` skips Git generation. Running `bootJar` packages the current
metadata at `BOOT-INF/classes/git.properties`. The plain JAR and `bootRun` omit it.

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

Gradle tracks the generated content, including the build host and Git configuration by default. A change to
`git.properties` can also cause tasks such as `test` to run again. If those tasks never rely on
Git metadata, add [runtime classpath normalization](https://docs.gradle.org/current/userguide/build_cache_concepts.html#normalization)
to the consuming project's `build.gradle.kts`:

```kotlin
normalization {
    runtimeClasspath {
        ignore("git.properties")
    }
}
```

This applies to all runtime classpath inputs in that project. The JAR still contains the current
metadata. Leave normalization disabled if a task uses these properties to determine its result.

### Branch detection on CI

CI runners often check out a commit with a detached HEAD. To populate `git.branch`, the plugin
first checks for a non-blank branch override, then looks for a ref from the active CI provider.
If neither is available, it uses the local Git branch or the commit ID on a detached HEAD.

For each provider, the plugin checks these variables from left to right and skips blank values.

| CI provider | Branch or tag variables in priority order |
| --- | --- |
| AWS CodeBuild | `CODEBUILD_WEBHOOK_HEAD_REF`, `CODEBUILD_WEBHOOK_TRIGGER`, `CODEBUILD_SOURCE_VERSION` |
| Azure Pipelines | `SYSTEM_PULLREQUEST_SOURCEBRANCH`, `BUILD_SOURCEBRANCH` |
| Bamboo | `bamboo_repository_pr_sourceBranch`, `bamboo_planRepository_branch`, `bamboo_planRepository_branchName`, `BAMBOO_PLANREPOSITORY_BRANCH` |
| Bitbucket Pipelines | `BITBUCKET_BRANCH`, `BITBUCKET_TAG` |
| CircleCI | `CIRCLE_BRANCH`, `CIRCLE_TAG` |
| GitHub Actions | `GITHUB_HEAD_REF`, `GITHUB_REF_NAME` |
| GitLab CI | `CI_COMMIT_REF_NAME` |
| Jenkins | `CHANGE_BRANCH`, `BRANCH_NAME`, `GIT_LOCAL_BRANCH`, `GIT_BRANCH` |
| TeamCity | `TEAMCITY_BUILD_BRANCH`, `teamcity.build.branch` |
| Travis CI | `TRAVIS_BRANCH` |

For Jenkins, the plugin drops the `origin/` prefix from `GIT_BRANCH`.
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

### Available Properties

```properties
git.branch=main
git.build.host=localHost
git.build.user.email=john.smith@gradlemail.com
git.build.user.name=John Smith
git.closest.tag.commit.count=0
git.closest.tag.name=release/v1
git.commit.id=e2f8a7bb72036e7a7a03ba243ca0414914cdfa82
git.commit.id.abbrev=e2f8a7b
git.commit.id.describe=release/v1
git.commit.message.full=Merge pull request #1 from hndrs/prepare-initial-release\n\nPreparation of first release. Covers important cache test cases and cleans up code
git.commit.message.short=Merge pull request #1 from hndrs/prepare-initial-release
git.commit.signed=true
git.commit.time=2023-05-24T21:42:38Z
git.commit.user.email=john.smith@gradlemail.com
git.commit.user.name=John Smith
git.remote.origin.url=git@github.com:hndrs/gradle-git-properties-plugin.git
git.tags=release/v1,stable
```
