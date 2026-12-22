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
  <a href="docs/configuration.md">Configuration</a> ·
  <a href="#examples">Examples</a> ·
  <a href="docs/migration.md">Migration</a> ·
  <a href="CHANGELOG.md">Changelog</a>
</p>

This Gradle plugin packages a `git.properties` resource with your JVM application.
Read it at startup or include the commit ID in a diagnostic report to find the
source code behind a running deployment.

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

From a Git checkout with at least one commit, process the resources and inspect the file.

```bash
./gradlew processResources
cat build/resources/main/git.properties
```

`generateGitProperties` writes to `build/generated/resources/git/git.properties`.
With the Java plugin, `processResources` copies the file to `build/resources/main/git.properties`.
Running `classes` or `jar` includes both steps automatically.

## Examples

### Select Git properties

For a deployment report, you might need only the branch and commit ID. Add
this block to `build.gradle.kts`.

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

### Read the commit from Java

Load the resource from the classpath so the same code works in a packaged JAR
and when running from Gradle.

```java
import java.io.IOException;
import java.util.Properties;

class BuildInfo {
    static String commit() throws IOException {
        var git = new Properties();
        try (var stream = BuildInfo.class.getResourceAsStream("/git.properties")) {
            if (stream != null) git.load(stream);
        }
        return git.getProperty("git.commit.id.abbrev", "unknown");
    }
}
```

### Use Spring Boot Actuator

Spring Boot automatically loads `git.properties` from the classpath into a `GitProperties` bean.
With the plugin defaults, [Actuator’s `info` endpoint](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html#actuator.endpoints.info.git-commit-information)
can report the branch, commit ID and commit time when you expose it.

### Common tasks

- [Choose from all available properties](docs/configuration.md#available-properties)
- [Point a nested Gradle build at the Git checkout](docs/configuration.md#select-the-git-repository)
- [Read the closest tag and commit count](docs/configuration.md#tags-and-commit-descriptions)
- [Resolve the branch on CI](docs/configuration.md#branch-detection-on-ci)
- [Include metadata only in a Spring Boot JAR](docs/configuration.md#include-git-metadata-only-in-a-spring-boot-jar)
- [Keep tests up to date when only Git metadata changes](docs/configuration.md#build-cache-and-runtime-classpaths)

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
on Java 17, 21 and 25. See [cache behavior](docs/configuration.md#isolated-projects-and-configuration-cache)
and [how to run the tests](src/TESTING.md).

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Gradle cannot find `gitProperties` | The extension requires version 2.0.0 or later. See the [1.0.0 instructions](https://github.com/hndrs/gradle-git-properties-plugin/blob/v1.0.0/README.md) for task configuration. |
| Git metadata cannot be read | Check that the repository has a commit and the [Git directory](docs/configuration.md#select-the-git-repository) points to the right checkout. |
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
