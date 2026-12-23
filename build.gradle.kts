import io.github.gmazzo.gradle.testkit.jacoco.JacocoAgentPropertiesTask
import org.gradle.api.attributes.plugin.GradlePluginApiVersion

plugins {
    `kotlin-dsl`
    signing
    jacoco
    alias(libs.plugins.testkit.jacoco)
    alias(libs.plugins.plugin.publish)
    alias(libs.plugins.sonarqube)
}

group = "io.hndrs.gradle"
version = "2.0.0"
description = "Generate git.properties for JVM applications."

kotlin {
    jvmToolchain(17)
    compilerOptions {
        freeCompilerArgs.add("-Xjsr305=strict")
    }
}

repositories {
    mavenCentral()
}

java {
    withSourcesJar()
    withJavadocJar()
}

listOf(configurations.apiElements, configurations.runtimeElements).forEach { variant ->
    variant.configure {
        attributes.attribute(GradlePluginApiVersion.GRADLE_PLUGIN_API_VERSION_ATTRIBUTE, objects.named("8.14.9"))
    }
}

tasks.withType<Jar>().configureEach {
    from(layout.projectDirectory.file("LICENSE")) {
        into("META-INF")
    }
}

gradlePlugin {
    website.set("https://github.com/hndrs/gradle-git-properties-plugin")
    vcsUrl.set("https://github.com/hndrs/gradle-git-properties-plugin.git")
    plugins {
        create("gitPropertiesPlugin") {
            id = "io.hndrs.git-properties"
            displayName = "Gradle Git Properties"
            implementationClass = "io.hndrs.gradle.plugin.git.properties.GitPropertiesPlugin"
            description = project.description
            tags.set(listOf("git", "properties", "spring", "kotlin", "configuration-cache", "spring-boot"))
        }
    }
}

val signingKey = providers.gradleProperty("signingKey")
val signingPassword = providers.gradleProperty("signingPassword")
signing {
    isRequired = gradle.startParameter.taskNames.any { it.substringAfterLast(':') == "publishPlugins" }
    if (signingKey.isPresent && signingPassword.isPresent) {
        useInMemoryPgpKeys(signingKey.get().replace("\\n", "\n"), signingPassword.get())
    }
}

dependencies {
    implementation(libs.jgit)
    testImplementation(libs.mockk)
}

val functionalTest = sourceSets.create("functionalTest")
val consumerTest = sourceSets.create("consumerTest")
gradlePlugin.testSourceSets(functionalTest)

listOf(functionalTest, consumerTest).forEach { suite ->
    kotlin.sourceSets.named(suite.name) { kotlin.srcDir("src/testKit/kotlin") }
}

listOf(sourceSets.test.get(), functionalTest, consumerTest).forEach { suite ->
    dependencies {
        add(suite.implementationConfigurationName, libs.kotest.assertions.core)
        add(suite.implementationConfigurationName, libs.kotest.runner.junit5)
    }
}
dependencies {
    add(consumerTest.implementationConfigurationName, gradleTestKit())
    add(consumerTest.implementationConfigurationName, libs.jgit)
    add(functionalTest.implementationConfigurationName, libs.jgit)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    failOnNoDiscoveredTests.set(true)
}

fun Test.configureTestKit(suite: SourceSet) {
    group = "verification"
    testClassesDirs = suite.output.classesDirs
    classpath = suite.runtimeClasspath
    // Run TestKit on the build JVM while compiling the plugin for Java 17.
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(JavaVersion.current().majorVersion))
    })
    providers.gradleProperty("testGradleVersion").orNull?.let {
        systemProperty("testGradleVersion", it)
    }
}

val functionalTestTask = tasks.register<Test>("functionalTest") {
    description = "Run TestKit with the wrapper or -PtestGradleVersion."
    configureTestKit(functionalTest)
}

val pluginRepository = layout.buildDirectory.dir("test-plugin-repository")
publishing.repositories.maven {
    name = "testPlugin"
    url = pluginRepository.get().asFile.toURI()
}

val cleanPluginRepository = tasks.register<Delete>("cleanPluginRepository") {
    delete(pluginRepository)
}
tasks.withType<PublishToMavenRepository>().configureEach {
    if (name.endsWith("ToTestPluginRepository")) dependsOn(cleanPluginRepository)
}

val consumerTestTask = tasks.register<Test>("consumerTest") {
    configureTestKit(consumerTest)
    description = "Resolve the locally published plugin from standalone Kotlin and Groovy builds."
    dependsOn("publishAllPublicationsToTestPluginRepository")
    // Consumers resolve an exact version. Maven rewrites the version index timestamp on every publication.
    inputs.files(fileTree(pluginRepository) { exclude("**/maven-metadata.xml*") })
        .withPropertyName("publishedPlugin")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("pluginRepository", pluginRepository.get().asFile.absolutePath)
    systemProperty("pluginVersion", project.version.toString())
}

tasks.check { dependsOn(functionalTestTask, consumerTestTask) }

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

// TestKit records coverage in the functional suite's execution data.
tasks.withType<JacocoAgentPropertiesTask>().configureEach {
    jacocoExecFile.set(layout.buildDirectory.file("jacoco/functionalTest.exec"))
}

tasks.jacocoTestReport {
    dependsOn(tasks.test, functionalTestTask)
    executionData(functionalTestTask.get())
    reports {
        xml.required.set(true)
    }
}

sonar {
    properties {
        property("sonar.projectKey", "hndrs_gradle-git-properties-plugin")
        property("sonar.organization", "hndrs")
        property("sonar.host.url", "https://sonarcloud.io")
        property("sonar.exclusions", "**/example/**")
    }
}
