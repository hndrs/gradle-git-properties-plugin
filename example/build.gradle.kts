import io.hndrs.gradle.plugin.git.properties.GenerateGitPropertiesTask

plugins {
    id("io.hndrs.git-properties")
    java
}

tasks.named<GenerateGitPropertiesTask>("generateGitProperties") {
    dotGitDirectory.set(layout.projectDirectory.dir("../.git"))
}
