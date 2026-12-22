package io.hndrs.gradle.plugin.git.properties.data

import io.hndrs.gradle.plugin.git.properties.renderProperties
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class GitPropertiesProviderChainTest : StringSpec({
    "combines all properties without changing their types" {
        val providers = setOf(
            GitPropertyProvider { mapOf("key" to "value") },
            GitPropertyProvider { mapOf("key1" to "value1") },
            GitPropertyProvider { mapOf("key2" to "value2") },
            GitPropertyProvider { mapOf("key3" to 3) },
        )
        GitPropertiesProviderChain(providers).get() shouldBe mapOf(
            "key" to "value",
            "key1" to "value1",
            "key2" to "value2",
            "key3" to 3,
        )
    }

    "a later provider can replace an earlier value with null" {
        val providers = setOf(
            GitPropertyProvider { mapOf("branch" to "main", "count" to 0) },
            GitPropertyProvider { mapOf("branch" to null) }
        )

        GitPropertiesProviderChain(providers).get() shouldBe mapOf("branch" to null, "count" to 0)
    }

    "renders the combined properties in key order" {
        val providers = setOf(
            GitPropertyProvider { mapOf("key3" to 3) },
            GitPropertyProvider { mapOf("key2" to "value2") },
            GitPropertyProvider { mapOf("key" to "value") },
            GitPropertyProvider { mapOf("key1" to "value1") },
        )
        val values = GitPropertiesProviderChain(providers).get()
        renderProperties(values) shouldBe "key=value\nkey1=value1\nkey2=value2\nkey3=3\n"
    }
})
