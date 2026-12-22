# Running the tests

Run `./gradlew test functionalTest consumerTest` for the full suite.

| What to check | Command |
| --- | --- |
| Unit tests for providers, task defaults and property formatting | `./gradlew test` |
| Plugin behaviour in real Gradle builds | `./gradlew functionalTest --tests '*.behavior.*'` |
| All cache and up-to-date scenarios | `./gradlew functionalTest --tests '*.cache.*'` |
| Configuration cache reuse | `./gradlew functionalTest --tests '*ConfigurationCacheFunctionalTest'` |
| Build cache restoration, including tags | `./gradlew functionalTest --tests '*BuildCacheFunctionalTest'` |
| Parallel subprojects with distinct settings | `./gradlew functionalTest --tests '*IsolatedProjectsBuildCacheFunctionalTest'` |
| Up-to-date checks | `./gradlew functionalTest --tests '*UpToDateFunctionalTest'` |
| Published plugin in Kotlin and Groovy builds | `./gradlew consumerTest` |

## Reading cache tests

- **Configuration cache** checks that Gradle reuses the configured build when Git metadata
  or environment variables change. The task can still run and produce new output.
- **Build cache** checks that Gradle restores a previous result (`FROM_CACHE`) after
  outputs are removed or inputs return to an earlier state.
- **Up-to-date** checks that Gradle keeps the existing output (`UP_TO_DATE`) when a
  change does not affect the selected properties.

The configuration cache and up-to-date suites disable the build cache. Tests that
also restore outputs live in the build cache suites.

## Gradle compatibility

Functional and consumer builds run with Isolated Projects and the configuration cache.
Gradle warnings and configuration cache problems fail these builds. Both suites use
`src/testKit` to select the isolation flag for the Gradle version under test.

Use `./gradlew functionalTest consumerTest -PtestGradleVersion=8.14.9` to run TestKit
against a specific Gradle version. Omit the property to use the wrapper and include
the Spring Boot packaging tests.
