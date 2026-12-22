# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased] (2.0.0)

### Added

- Configure `branchName`, `continueOnError` and `output` through the `gitProperties` extension.
- Expose the tag and commit count from `git.commit.id.describe` as `git.closest.tag.name` and `git.closest.tag.commit.count`.
- Select a Git repository with `gitProperties.dotGitDirectory` when the Gradle and Git roots differ.
- Configure the length of `git.commit.id.abbrev` with `commitIdAbbrevLength` (default 7).
- Detect Git branches on AWS CodeBuild, Azure Pipelines, Bamboo, Bitbucket Pipelines, CircleCI, Jenkins and TeamCity.
- List annotated and lightweight tags pointing to HEAD in `git.tags`.
- Generate `git.commit.id.describe` when an annotated or lightweight tag is reachable from HEAD.
- Select which properties to write to `git.properties` with `includeKeys` and `excludeKeys`.

### Changed

- **Breaking change** — Gradle 8.14.9 or later is required.
- **Breaking change** — `generateGitProperties` now writes to `build/generated/resources/git/git.properties`.
  Run `processResources` to populate `build/resources/main/git.properties` in Java projects.
  See the [migration guide](docs/migration.md).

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