package io.hndrs.gradle.plugin.git.properties.data

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.net.InetAddress

class BuildHostPropertiesProviderTest : StringSpec({
    "reports the local hostname as the build host" {
        BuildHostPropertiesProvider().get() shouldBe mapOf("git.build.host" to InetAddress.getLocalHost().hostName)
    }
})
