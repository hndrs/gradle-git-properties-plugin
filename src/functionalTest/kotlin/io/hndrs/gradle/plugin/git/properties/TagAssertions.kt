package io.hndrs.gradle.plugin.git.properties

import io.kotest.assertions.assertSoftly
import io.kotest.matchers.maps.shouldNotContainKey
import java.util.Properties

internal const val DESCRIBE = "git.commit.id.describe"
internal const val TAGS = "git.tags"
internal const val CLOSEST_TAG = "git.closest.tag.name"
internal const val COMMIT_COUNT = "git.closest.tag.commit.count"

internal fun Properties.assertNoTagProperties() {
    assertSoftly(this) {
        this shouldNotContainKey DESCRIBE
        this shouldNotContainKey CLOSEST_TAG
        this shouldNotContainKey COMMIT_COUNT
        this shouldNotContainKey TAGS
    }
}
