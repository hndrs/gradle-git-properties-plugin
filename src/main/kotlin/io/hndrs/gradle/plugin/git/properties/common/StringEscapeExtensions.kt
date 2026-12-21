package io.hndrs.gradle.plugin.git.properties.common

fun String.escapeLF(): String {
    return this.replace("\n", "\\n")
}

// Properties.load(InputStream) reads ISO-8859-1. Escape each non-ASCII UTF-16 code unit.
internal fun String.escapePropertyValue(): String = buildString {
    this@escapePropertyValue.forEachIndexed { index, char ->
        when (char) {
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            '\u000c' -> append("\\f")
            ' ' -> append(if (index == 0) "\\ " else " ")
            in '!'..'~' -> append(char)
            else -> append("\\u").append(char.code.toString(16).padStart(4, '0'))
        }
    }
}
