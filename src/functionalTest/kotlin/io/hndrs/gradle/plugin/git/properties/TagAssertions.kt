package io.hndrs.gradle.plugin.git.properties

import io.kotest.assertions.assertSoftly
import io.kotest.matchers.shouldBe
import java.util.Properties

internal const val DESCRIBE = "git.commit.id.describe"
internal const val TAGS = "git.tags"
internal const val CLOSEST_TAG = "git.closest.tag.name"
internal const val COMMIT_COUNT = "git.closest.tag.commit.count"

internal fun Properties.assertNoTagProperties() {
    assertSoftly(this) {
        this[DESCRIBE] shouldBe null
        this[CLOSEST_TAG] shouldBe null
        this[COMMIT_COUNT] shouldBe null
        this[TAGS] shouldBe null
    }
}
