# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased] (2.0.0)

### Added

- Use typed Gradle providers such as `gitProperties.metadata.commit.id` in other tasks.
- Configure `branchName`, `continueOnError` and `output` through the `gitProperties` extension.
- Set `gitProperties.includeInResources` to `false` to keep `git.properties` out of Java resources while retaining manual generation.
- Read Git metadata from linked worktrees and submodules via their `.git` files.
- Support parallel subproject builds with Gradle's Isolated Projects enabled.
- Expose the tag and commit count from `git.commit.id.describe` as `git.closest.tag.name` and `git.closest.tag.commit.count`.
- Select a Git repository with `gitProperties.dotGitDirectory` when the Gradle and Git roots differ.
- Configure the length of `git.commit.id.abbrev` with `commitIdAbbrevLength` (default 7).
- Detect Git branches on AWS CodeBuild, Azure Pipelines, Bamboo, Bitbucket Pipelines, CircleCI, Jenkins and TeamCity.
- List annotated and lightweight tags pointing to HEAD in `git.tags`.
- Generate `git.commit.id.describe` when an annotated or lightweight tag is reachable from HEAD.
- Select which properties to write to `git.properties` with `includeKeys` and `excludeKeys`.
- Inspect the checkout, branch source and property selection with `gitPropertiesReport`.

### Changed

- **Breaking change** — `GenerateGitPropertiesTask` is now internal. Configure the generator through the
  [extension](docs/migration.md#configure-the-extension) and use `tasks.named("generateGitProperties")`
  to consume its output. Replace `--continue-on-error` with `continueOnError.set(true)`.
- **Breaking change** — Replace `--branch-name` with a provider on [`gitProperties.branchName`](docs/migration.md#supply-a-branch-from-the-command-line).
- **Breaking change** — Gradle 8.14.9 or later is required.
- **Breaking change** — The Git readers and provider chain are now internal.
  `PropertiesFileWriter` and `String.escapeLF()` have been removed.
  Use [metadata providers](README.md#use-git-metadata-in-gradle-tasks) or the generated file instead.
- **Breaking change** — `generateGitProperties` now writes to `build/generated/resources/git/git.properties`.
  Run `processResources` to populate `build/resources/main/git.properties` in Java projects.
  See the [migration guide](docs/migration.md).
- Use the Gradle root project's `.git` by default and respect each project's configured build directory.
- Base up-to-date checks and build cache keys on the generated content. Changes to excluded properties
  or unrelated files in `.git` no longer invalidate the task.

### Fixed

- Run the task supplying `branchName` before generating `git.properties` or consuming `metadata.branch` as a task input.
- Prefer the source branch for GitLab merge requests and Travis CI pull requests.
- Preserve commit timestamps beyond the January 2038 limit in `git.commit.time` and `metadata.commit.time`.
- Refresh Git metadata when Gradle reuses the configuration cache.
- Remove stale `git.properties` files when a Git read fails with `continueOnError` enabled.
- Preserve Unicode, backslashes and whitespace in property values, including multi-line commit messages.
- Strip credentials, query strings and fragments from remote URLs while preserving SSH login names.
- Ignore blank branch names and disabled CI providers when detecting the branch.
- Prevent `generateGitProperties` and `processResources` from writing to the same directory by default.

## [1.0.0]

### Added

- resolution of the following git properties
    - `git.commit.id`
    - `git.commit.id.abbrev`
    - `git.commit.user.name`
    - `git.commit.user.email`
    - `git.commit.time`
    - `git.commit.message.short`
    - `git.commit.message.full`
    - `git.branch`
    - `git.remote.origin.url`
    - `git.build.host`
    - `git.build.user.name`
    - `git.build.user.email`
- gradle `--configuration-cache` support
- allows continuing build with `generateGitProperties --continue-on-error` option

[unreleased]: https://github.com/hndrs/gradle-git-properties-plugin/compare/v1.0.0...HEAD

[1.0.0]: https://github.com/hndrs/gradle-git-properties-plugin/compare/7a9a8b9114cea8ce50e2985abe293260b91a5eab...v1.0.0
