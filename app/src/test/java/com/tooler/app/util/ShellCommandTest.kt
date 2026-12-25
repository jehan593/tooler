package com.tooler.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ShellCommandTest {
    private fun both(input: String, expected: String) {
        for (tile in listOf(false, true)) {
            assertEquals("tile=$tile, input=$input", expected, normalizeShellCommand(input, tile))
        }
    }

    @Test fun pipelineFormats() {
        val pipe = "dumpsys activity settings | grep max_phantom_processes"
        both(pipe, pipe)
        both("adb shell $pipe", pipe)
        both("  adb shell \"$pipe\"  ", pipe)
        both("adb.exe\t shell   '$pipe'", pipe)
    }

    @Test fun deviceCommands() {
        for (cmd in listOf("reboot", "reboot recovery", "reboot bootloader", "logcat -d", "logcat|grep Tooler", "reboot; echo done")) {
            both(cmd, cmd)
            both("adb $cmd", cmd)
            both("adb shell $cmd", cmd)
        }
    }

    @Test fun preserveArgumentBoundaries() {
        both("""adb shell "echo" "two words" """, """"echo" "two words"""")
        both("""adb shell "id" | grep "uid" """, """"id" | grep "uid"""")
        both("adb shell echo 'hello world'", "echo 'hello world'")
        both("adb shell 'echo \"hello world\"'", "echo \"hello world\"")
        both("adb shell \"echo \\\"hello world\\\"\"", "echo \"hello world\"")
        both("adb shell \"grep 'a\\.b'\"", "grep 'a\\.b'")
        both("adb shell 'unfinished", "'unfinished")
    }

    @Test fun escapedAndMultilinePayloads() {
        both("adb shell \"echo \\\$USER\"", "echo \$USER")
        both("adb shell \"echo \\\\path\"", "echo \\path")
        both("adb shell 'echo one\necho two'", "echo one\necho two")
        both("adb shell 'echo one' && echo 'two'", "'echo one' && echo 'two'")
        both("adb shell \"echo 'a b' | grep 'a' > out\"", "echo 'a b' | grep 'a' > out")
        both("adb shell \"echo \\\"unfinished\"", "echo \"unfinished")
        both("adb shell ''", "")
    }

    @Test fun leaveNativeScriptsAlone() {
        for (cmd in listOf("echo 'adb shell id'", "adblock", "adb-shell id", "echo ok\nadb shell id",
            "cat <<EOF\nadb shell reboot\nEOF", "\"/path with spaces/tool\"", "sh -c 'echo ok && id'")) {
            both(cmd, cmd)
        }
    }

    @Test fun preserveExistingAliasesAndHostCommands() {
        assertEquals("id", normalizeShellCommand("shell id", true))
        assertEquals("pm list packages", normalizeShellCommand("adb pm list packages", true))
        for (cmd in listOf("adb install foo.apk", "adb -s serial reboot", "adb rebooting", "shell id")) {
            assertEquals(cmd, normalizeShellCommand(cmd))
        }
    }
}
