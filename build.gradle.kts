plugins {
    `kotlin-dsl`
    signing
    jacoco
    alias(libs.plugins.plugin.publish)
    alias(libs.plugins.sonarqube)
}

group = "io.hndrs.gradle"
version = "1.0.0"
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
if (signingKey.isPresent && signingPassword.isPresent) {
    signing {
        useInMemoryPgpKeys(signingKey.get().replace("\\n", "\n"), signingPassword.get())
    }
}

dependencies {
    implementation(libs.jgit)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotest.assertions.core)
    testImplementation(libs.kotest.runner.junit5)
    testImplementation(libs.mockk)
}

tasks.test {
    useJUnitPlatform()
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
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
