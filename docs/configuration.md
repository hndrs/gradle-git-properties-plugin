# Configuration

These examples use the upcoming release and Kotlin DSL. Configure the plugin in
each project that needs Git metadata. The defaults generate every available property
and include the file in the main Java resources.

| Extension property | Default | Purpose |
| --- | --- | --- |
| [`dotGitDirectory`](#select-the-git-repository) | Gradle root's `.git` | Select the Git checkout. |
| [`includeKeys`](#select-properties) | Empty set | An empty set selects all available keys. |
| [`excludeKeys`](#select-properties) | Empty set | Omit these keys even if explicitly included. |
| [`commitIdAbbrevLength`](#abbreviated-commit-id) | `7` | Set the length of `git.commit.id.abbrev` from 2 to 40. |
| [`includeInResources`](#include-git-metadata-only-in-a-spring-boot-jar) | `true` | Let `processResources` copy the generated file. |

## Select properties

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

## Abbreviated commit ID

By default, `git.commit.id.abbrev` contains the first seven characters of the commit ID.
Set `commitIdAbbrevLength` to a value from 2 to 40 to choose a different prefix length.

```kotlin
gitProperties {
    commitIdAbbrevLength.set(12)
}
```

The prefix has a fixed length and may match more than one commit. This setting leaves
`git.commit.id` and `git.commit.id.describe` unchanged.

## Select the Git repository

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

## Configure the generation task

Use `generateGitProperties` for task-specific settings. Its `output` defaults to
`build/generated/resources/git/git.properties`. Keep that file outside the destination
of `processResources` to avoid overlapping outputs.

A Git read failure stops the build by default. Run
`./gradlew generateGitProperties --continue-on-error` to remove any previous output
and continue without it. Invalid property names and abbreviation lengths still fail.
To set a branch explicitly, use `branchName.set("release")` on the task or
[pass a command-line override](#branch-detection-on-ci).

An explicit task setting takes precedence over the corresponding extension setting.

```kotlin
import io.hndrs.gradle.plugin.git.properties.GenerateGitPropertiesTask

tasks.named<GenerateGitPropertiesTask>("generateGitProperties") {
    dotGitDirectory.set(layout.projectDirectory.dir(".git"))
    continueOnError.set(false)
    output.set(layout.buildDirectory.file("custom/git.properties"))
}
```

## Include Git metadata only in a Spring Boot JAR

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

## Isolated Projects and configuration cache

The plugin supports [Isolated Projects](https://docs.gradle.org/current/userguide/isolated_projects.html)
and the configuration cache. Apply the plugin in each subproject that needs Git metadata.
Subprojects can share the root checkout while using different settings and output directories.

On Gradle 9.7 or later, run `./gradlew processResources --isolated-projects --build-cache`.
On earlier supported versions, replace `--isolated-projects` with
`-Dorg.gradle.unsafe.isolated-projects=true`.

Gradle can reuse the configuration after a commit. The plugin reads Git metadata when Gradle
checks the task inputs, so the generated resource still reflects the current checkout.

## Build cache and runtime classpaths

The build cache stores the generated file. Gradle can restore it when the selected
metadata matches an earlier build, even in a different checkout. A change to
`git.properties` can also cause tasks such as `test` to run again. If those tasks never rely on
Git metadata, add [runtime classpath normalization](https://docs.gradle.org/current/userguide/build_cache_concepts.html#normalization)
to the consuming project's `build.gradle.kts`.

```kotlin
normalization {
    runtimeClasspath {
        ignore("git.properties")
    }
}
```

This applies to all runtime classpath inputs in that project. The JAR still contains the current
metadata. Leave normalization disabled if a task uses these properties to determine its result.

## Tags and commit descriptions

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
| GitLab CI | `CI_COMMIT_REF_NAME` |
| Jenkins | `CHANGE_BRANCH`, `BRANCH_NAME`, `GIT_LOCAL_BRANCH`, `GIT_BRANCH` |
| TeamCity | `TEAMCITY_BUILD_BRANCH`, `teamcity.build.branch` |
| Travis CI | `TRAVIS_BRANCH` |

For Jenkins, the plugin removes `refs/remotes/` and then `origin/` from `GIT_BRANCH` when present.
Azure and CodeBuild refs such as `refs/heads/feature/login` become `feature/login`.
CodeBuild accepts `branch/` and `tag/` webhook triggers. For `CODEBUILD_SOURCE_VERSION`,
only explicit `refs/heads/` and `refs/tags/` values are used.

On [TeamCity](https://www.jetbrains.com/help/teamcity/predefined-build-parameters.html),
set the build parameter `env.TEAMCITY_BUILD_BRANCH` to `%teamcity.build.branch%`
to expose the branch to Gradle. The plugin ignores the `<default>` placeholder.

To override detection for a single run, pass the branch name to the task.

```bash
./gradlew generateGitProperties --branch-name="feature/login"
```

## Available properties

This example shows all supported keys. Missing and blank values are omitted.
The build user comes from Git configuration, while the commit user is the author.
The file can include email addresses, commit messages, the remote URL and the build
machine's hostname. Review the keys before distributing an artifact.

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

[Migration from 1.0.0](migration.md) · [README](../README.md)
