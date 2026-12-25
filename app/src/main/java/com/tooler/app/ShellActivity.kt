package com.tooler.app

import android.content.Intent
import android.content.pm.ShortcutManager
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.text.input.TextFieldState
import com.tooler.app.customtiles.ShellCommandField
import com.tooler.app.customtiles.CommandScrollbar
import androidx.compose.ui.unit.dp
import com.tooler.app.shortcuts.ShellShortcut
import com.tooler.app.ui.theme.ToolerTheme
import com.tooler.app.util.ShizukuUtils
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

class ShellActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action == Intent.ACTION_CREATE_SHORTCUT) {
            val manager = getSystemService(ShortcutManager::class.java)
            setResult(RESULT_OK, manager.createShortcutResultIntent(ShellShortcut.shortcutInfo(this)))
            finish()
            return
        }
        ShellShortcut.refreshPinnedIcon(this)
        // Launcher intents can be sent by other apps. Only run commands entered in this UI.
        setContent { ToolerTheme { ShellScreen() } }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ShellScreen() {
        val clipboard = LocalClipboardManager.current
        val scope = rememberCoroutineScope()
        val input = remember { TextFieldState() }
        var output by remember { mutableStateOf("") }
        var truncated by remember { mutableStateOf(false) }
        var status by remember { mutableStateOf("") }
        var job by remember { mutableStateOf<Job?>(null) }
        val scroll = rememberScrollState()
        LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }

        fun run() {
            if (!ShizukuUtils.isGranted()) {
                status = "Start Shizuku and grant Tooler access in Settings, then retry."
                return
            }
            val command = input.text.toString()
            output = ""
            truncated = false
            status = "Running…"
            job = scope.launch {
                try {
                    shellOutput(command).collect { event ->
                        when (event) {
                            is ShellEvent.Output -> {
                                val combined = output + event.text
                                truncated = truncated || combined.length > OUTPUT_LIMIT
                                output = combined.takeLast(OUTPUT_LIMIT)
                            }
                            is ShellEvent.Exit -> status = "Exit code ${event.code}"
                        }
                    }
                } catch (e: CancellationException) {
                    status = "Stopped"
                    throw e
                } catch (e: Exception) {
                    status = e.message ?: "Shell unavailable"
                } finally {
                    job = null
                }
            }
        }

        Scaffold(
            modifier = Modifier.imePadding(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            topBar = {
                TopAppBar(
                    title = { Text("ADB Shell") },
                    navigationIcon = {
                        IconButton(onClick = { finish() }) {
                            Icon(painterResource(R.drawable.ic_arrow_back), "Back")
                        }
                    }
                )
            }
        ) { padding ->
            val colors = MaterialTheme.colorScheme
            val cardColors = CardDefaults.cardColors(containerColor = colors.surface)
            Column(
                Modifier.padding(padding).fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = cardColors
                ) {
                    Column(Modifier.padding(12.dp)) {
                        ShellCommandField(
                            state = input,
                            label = "Enter command",
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            leadingIcon = {
                                Icon(painterResource(R.drawable.ic_terminal), null, tint = colors.primary)
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                val paste = clipboard.getText()?.text ?: return@IconButton
                                input.edit {
                                    val start = selection.min
                                    replace(start, selection.max, paste)
                                    selection = TextRange(start + paste.length)
                                }
                            }) { Icon(painterResource(R.drawable.ic_paste), "Paste command") }
                            IconButton(enabled = input.text.isNotEmpty(), onClick = { input.edit { replace(0, length, "") } }) {
                                Icon(painterResource(R.drawable.ic_clear), "Clear command")
                            }
                            Spacer(Modifier.weight(1f))
                            if (job != null) {
                                Button(onClick = { job?.cancel() }) { Text("Stop") }
                            } else {
                                Button(enabled = input.text.isNotBlank(), onClick = { run() }) { Text("Run") }
                            }
                        }
                    }
                }
                if (status.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        shape = RoundedCornerShape(12.dp),
                        colors = cardColors
                    ) {
                        Row(
                            Modifier.padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Output", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            IconButton(enabled = output.isNotEmpty(), onClick = {
                                clipboard.setText(AnnotatedString(output))
                            }) { Icon(painterResource(R.drawable.ic_copy), "Copy output") }
                        }
                        Box(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, bottom = 12.dp)) {
                            Column(Modifier.verticalScroll(scroll).padding(end = 10.dp)) {
                                if (output.isNotEmpty()) {
                                    SelectionContainer {
                                        Text(output, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                                Text(
                                    if (truncated) "$status · Earlier output trimmed" else status,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            CommandScrollbar(scroll, colors.outline, Modifier.matchParentSize())
                        }
                    }
                }
            }
        }
    }
}

private const val OUTPUT_LIMIT = 65_536

private sealed interface ShellEvent {
    data class Output(val text: String) : ShellEvent
    data class Exit(val code: Int) : ShellEvent
}

private fun shellOutput(command: String) = flow<ShellEvent> {
    val process = ShizukuUtils.startShell(command)
    coroutineScope {
        // Destroy the remote process on cancellation even while read() blocks on a quiet pipe.
        val cleanup = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                runCatching { process.destroy() }
            }
        }
        try {
            ParcelFileDescriptor.AutoCloseInputStream(process.inputStream).bufferedReader().use { reader ->
                val buffer = CharArray(4096)
                while (isActive) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    emit(ShellEvent.Output(String(buffer, 0, count)))
                }
            }
            emit(ShellEvent.Exit(process.waitFor()))
        } finally {
            cleanup.cancel()
        }
    }
}.flowOn(Dispatchers.IO)
