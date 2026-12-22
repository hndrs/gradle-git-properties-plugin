plugins {
    id("io.hndrs.git-properties")
    java
}

gitProperties {
    dotGitDirectory.set(layout.projectDirectory.dir("../.git"))
}
