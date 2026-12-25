package com.tooler.app.customtiles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/**
 * Command input shared by the shell and custom-tile editor.
 *
 * Built on the state-based [BasicTextField] instead of the legacy `value`/`onValueChange`
 * `OutlinedTextField` overload so the box can own a real [ScrollState]: it grows to four lines,
 * scrolls its own text beyond that, and draws a thin [CommandScrollbar] only while there is
 * something to scroll. The platform drives that scroll state, so a drag inside the box scrolls the
 * command text rather than the editor Column behind it, and the caret is scrolled back into view
 * while typing. The [OutlinedTextFieldDefaults.DecorationBox] wrapper only supplies the Material
 * outline and label, keeping the box visually identical to the other fields on the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShellCommandField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    textStyle: androidx.compose.ui.text.TextStyle = LocalTextStyle.current,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val scrollState = rememberScrollState()
    val lineLimits = remember {
        TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 4)
    }
    val fieldColors = OutlinedTextFieldDefaults.colors()

    val decorator = remember(state, interactionSource, label, colorScheme, fieldColors, leadingIcon) {
        object : TextFieldDecorator {
            @Composable
            override fun Decoration(innerTextField: @Composable () -> Unit) {
                OutlinedTextFieldDefaults.DecorationBox(
                    value = state.text.toString(),
                    innerTextField = {
                        Box {
                            // Reserve a narrow gutter on the trailing edge so the scrollbar
                            // never draws on top of the command text.
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = ScrollbarGutter)
                            ) {
                                innerTextField()
                            }
                            CommandScrollbar(
                                scrollState = scrollState,
                                color = colorScheme.outline,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                    },
                    enabled = true,
                    singleLine = false,
                    visualTransformation = VisualTransformation.None,
                    interactionSource = interactionSource,
                    isError = false,
                    label = { Text(label) },
                    leadingIcon = leadingIcon,
                    colors = fieldColors,
                    container = {
                        OutlinedTextFieldDefaults.Container(
                            enabled = true,
                            isError = false,
                            interactionSource = interactionSource,
                            colors = fieldColors,
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                )
            }
        }
    }

    BasicTextField(
        state = state,
        modifier = modifier.fillMaxWidth(),
        textStyle = textStyle.copy(color = colorScheme.onSurfaceVariant),
        lineLimits = lineLimits,
        scrollState = scrollState,
        interactionSource = interactionSource,
        cursorBrush = SolidColor(colorScheme.primary),
        decorator = decorator
    )
}

private val ScrollbarGutter = 10.dp
private val ScrollbarThickness = 3.dp
private val MinScrollbarThumb = 16.dp

/**
 * A thin rounded thumb on the trailing edge, drawn only while [scrollState] can move. Both the
 * thumb size and its position come from the live scroll state, so it tracks text dragged, the
 * caret moving, and content growing past four lines without any extra bookkeeping.
 */
@Composable
internal fun CommandScrollbar(
    scrollState: ScrollState,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val maxScroll = scrollState.maxValue
        if (maxScroll <= 0 || size.height <= 0f) return@Canvas

        val viewport = size.height
        val minThumb = MinScrollbarThumb.toPx().coerceAtMost(viewport)
        val thumbHeight = (viewport * (viewport / (viewport + maxScroll)))
            .coerceIn(minThumb, viewport)
        val scrolledFraction = (scrollState.value.toFloat() / maxScroll).coerceIn(0f, 1f)
        val thumbTop = (viewport - thumbHeight) * scrolledFraction
        val thickness = ScrollbarThickness.toPx()

        drawRoundRect(
            color = color,
            topLeft = Offset(size.width - thickness, thumbTop),
            size = Size(thickness, thumbHeight),
            cornerRadius = CornerRadius(thickness / 2f)
        )
    }
}