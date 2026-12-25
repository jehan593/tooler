package com.tooler.app.util

private val shellPrefix = Regex("""^(?:adb(?:\.exe)?[ \t]+)?shell[ \t]+""")
private val adbPrefix = Regex("""^adb(?:\.exe)?[ \t]+""")
private val deviceCommand = Regex("""^(?:reboot|logcat|bugreport)(?=[ \t\r\n;&|<>]|$)""")

/**
 * Translate a pasted host command once, just before passing it to sh -c. Never
 * rewrite individual lines, which may be quoted data or part of a here-document.
 */
internal fun normalizeShellCommand(command: String, legacyTile: Boolean = false): String {
    val text = command.trim()
    val shell = shellPrefix.find(text)
    if (shell != null && (legacyTile || text.startsWith("adb"))) {
        return unwrapHostArgument(text.substring(shell.value.length))
    }

    val adb = adbPrefix.find(text) ?: return text
    val body = text.substring(adb.value.length)
    // Tiles historically accepted "adb <any device command>". In the terminal
    // leave host-only operations such as adb install and device selectors alone.
    return if (legacyTile || deviceCommand.containsMatchIn(body)) body else text
}

// Only remove quotes if a single quoted argument spans the entire shell payload.
// For example, adb shell "echo" "two words" has two separate arguments.
private fun unwrapHostArgument(body: String): String {
    val quote = body.firstOrNull() ?: return body
    if (quote != '\'' && quote != '"') return body
    val result = StringBuilder()
    var i = 1
    while (i < body.length) {
        val ch = body[i++]
        if (ch == quote) return if (i == body.length) result.toString() else body
        if (quote == '"' && ch == '\\' && i < body.length) {
            // Remove one host-shell escaping layer, preserving regex escapes.
            when (body[i]) {
                '"', '\\', '$', '`' -> {
                    result.append(body[i++])
                    continue
                }
                '\n' -> {
                    i++
                    continue
                }
            }
        }
        result.append(ch)
    }
    return body // Let sh report an unmatched quote.
}
