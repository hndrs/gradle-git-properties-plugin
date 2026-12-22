package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.util.Properties

class PropertiesRendererTest : StringSpec({
    "renders one property per line with a final newline" {
        val rendered = renderProperties(mapOf("key1" to "value1", "key2" to "value2"))

        rendered shouldBe "key1=value1\nkey2=value2\n"
    }

    "escapes embedded newlines without splitting a property" {
        val rendered = renderProperties(mapOf("key1" to "MultiLine\nValue", "key2" to "value2"))

        rendered shouldBe "key1=MultiLine\\nValue\nkey2=value2\n"
    }

    "round trips commit text through Java Properties without creating extra keys" {
        val message = "  Grüße 🚀\tC:\\temp\\u1234\r\nsubject\rnext=value\u000cend\\"
        val values = mapOf("git.commit.message.full" to message, "git.branch" to "main")

        val loaded = Properties().apply { load(renderProperties(values).byteInputStream()) }
        loaded.toMap() shouldBe values
    }

    "renders properties in ascending key order" {
        val rendered = renderProperties(mapOf("key.c" to "C", "key.a" to "A", "key.b" to "B"))

        rendered shouldBe "key.a=A\nkey.b=B\nkey.c=C\n"
    }

    "omits null and blank values while retaining zero and false" {
        val rendered = renderProperties(mapOf("missing" to null, "blank" to "  ", "count" to 0, "signed" to false))

        rendered shouldBe "count=0\nsigned=false\n"
    }
})
