plugins {
    id("io.hndrs.publishing-info") version "4.0.0"
}

rootProject.name = "gradle-git-properties-plugin"

publishingInfo {
    github("hndrs/gradle-git-properties-plugin")
    inceptionYear = "2023"
    license("MIT") {
        url = "https://github.com/hndrs/gradle-git-properties-plugin/blob/main/LICENSE"
    }
    developer("Marvin Schramm", "marvin.schramm@gmail.com", id = "marvinschramm")
    organization("hndrs", "https://oss.hndrs.io")
}
