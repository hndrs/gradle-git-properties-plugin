package io.hndrs.gradle.plugin.git.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.engine.spec.tempfile
import io.kotest.matchers.shouldBe
import java.util.Properties

class PropertiesFileWriterTest : StringSpec({
    "writes one property per line with a final newline" {
        val file = tempfile()
        val writer = PropertiesFileWriter(mapOf("key1" to "value1", "key2" to "value2"))

        writer.writeTo(file)

        file.readText() shouldBe "key1=value1\nkey2=value2\n"
    }

    "escapes embedded newlines without splitting a property" {
        val writer = PropertiesFileWriter(mapOf("key1" to "MultiLine\nValue", "key2" to "value2"))

        writer.render() shouldBe "key1=MultiLine\\nValue\nkey2=value2\n"
    }

    "round trips commit text through Java Properties without creating extra keys" {
        val file = tempfile()
        val message = "  Grüße 🚀\tC:\\temp\\u1234\r\nsubject\rnext=value\u000cend\\"
        val values = mapOf("git.commit.message.full" to message, "git.branch" to "main")

        PropertiesFileWriter(values).writeTo(file)

        val loaded = file.inputStream().use { Properties().apply { load(it) } }
        loaded.toMap() shouldBe values
    }

    "renders properties in ascending key order" {
        val writer = PropertiesFileWriter(mapOf("key.c" to "C", "key.a" to "A", "key.b" to "B"))

        writer.render() shouldBe "key.a=A\nkey.b=B\nkey.c=C\n"
    }

    "omits null and blank values while retaining zero and false" {
        val writer = PropertiesFileWriter(mapOf("missing" to null, "blank" to "  ", "count" to 0, "signed" to false))

        writer.render() shouldBe "count=0\nsigned=false\n"
    }
})
