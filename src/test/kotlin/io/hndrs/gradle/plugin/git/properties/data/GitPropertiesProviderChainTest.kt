package io.hndrs.gradle.plugin.git.properties.data

import io.hndrs.gradle.plugin.git.properties.PropertiesFileWriter
import io.kotest.matchers.shouldBe
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.maps.shouldContainAll

class GitPropertiesProviderChainTest : StringSpec({


    "gets all values from all providers" {
        GitPropertiesProviderChain.of(
            GitPropertyProvider { mapOf("key" to "value") },
            GitPropertyProvider { mapOf("key1" to "value1") },
            GitPropertyProvider { mapOf("key2" to "value2") },
            GitPropertyProvider { mapOf("key3" to 3) },
        ).get() shouldContainAll mapOf(
            "key" to "value",
            "key1" to "value1",
            "key2" to "value2",
            "key3" to 3,
        )
    }

    "renders the combined properties in key order" {
        val values = GitPropertiesProviderChain.of(
            GitPropertyProvider { mapOf("key3" to 3) },
            GitPropertyProvider { mapOf("key2" to "value2") },
            GitPropertyProvider { mapOf("key" to "value") },
            GitPropertyProvider { mapOf("key1" to "value1") },
        ).get()
        PropertiesFileWriter(values).render() shouldBe "key=value\nkey1=value1\nkey2=value2\nkey3=3\n"
    }
})
