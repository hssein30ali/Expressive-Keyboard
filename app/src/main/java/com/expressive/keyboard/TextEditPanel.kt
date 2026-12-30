@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.expressive.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full Gboard-style Text Editing Panel styled in Material 3 Expressive.
 * Provides 4-way cursor arrows with hold-to-repeat, Select mode toggle,
 * Start/End jumps, Select All, Copy, Cut, Paste, Undo/Redo, and Backspace.
 */
@Composable
internal fun TextEditPanel(
    state: KeyboardState,
    actions: KeyboardActions,
    settings: KeyboardSettings,
    palette: KeyPalette,
    font: FontFamily
) {
    val gap = if (settings.landscape) 5.dp else 7.dp
    val keyShape = RoundedCornerShape(16.dp)
    val pillShape = RoundedCornerShape(22.dp)

    Row(
        modifier = Modifier
            .fillMaxSize()
            .panelSurface(palette)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Left / Center: D-Pad + Select Toggle + Start/End
        Column(
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            // Top row: Up arrow centered
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                Spacer(Modifier.weight(1f))
                RepeatEditKey(
                    icon = Icons.Rounded.KeyboardArrowUp,
                    label = null,
                    bg = palette.letter,
                    fg = palette.onLetter,
                    shape = keyShape,
                    font = font,
                    modifier = Modifier
                        .weight(1.25f)
                        .fillMaxHeight()
                ) { actions.editKey("up") }
                Spacer(Modifier.weight(1f))
            }

            // Middle row: Left, Select toggle, Right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.15f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                RepeatEditKey(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    label = null,
                    bg = palette.letter,
                    fg = palette.onLetter,
                    shape = keyShape,
                    font = font,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { actions.editKey("left") }

                val selecting = state.selectMode
                ActionEditKey(
                    icon = if (selecting) Icons.Rounded.CheckCircle else Icons.Rounded.SelectAll,
                    label = "Select",
                    bg = if (selecting) palette.accent else palette.accentSoft,
                    fg = if (selecting) palette.onAccent else palette.onAccentSoft,
                    shape = pillShape,
                    font = font,
                    modifier = Modifier
                        .weight(1.25f)
                        .fillMaxHeight()
                ) { actions.editKey("select") }

                RepeatEditKey(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    label = null,
                    bg = palette.letter,
                    fg = palette.onLetter,
                    shape = keyShape,
                    font = font,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { actions.editKey("right") }
            }

            // Bottom row: Start, Down arrow, End
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                ActionEditKey(
                    icon = Icons.Rounded.FirstPage,
                    label = if (settings.landscape) null else "Start",
                    bg = palette.func,
                    fg = palette.onFunc,
                    shape = keyShape,
                    font = font,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { actions.editKey("home") }

                RepeatEditKey(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    label = null,
                    bg = palette.letter,
                    fg = palette.onLetter,
                    shape = keyShape,
                    font = font,
                    modifier = Modifier
                        .weight(1.25f)
                        .fillMaxHeight()
                ) { actions.editKey("down") }

                ActionEditKey(
                    icon = Icons.Rounded.LastPage,
                    label = if (settings.landscape) null else "End",
                    bg = palette.func,
                    fg = palette.onFunc,
                    shape = keyShape,
                    font = font,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { actions.editKey("end") }
            }
        }

        // Right Column: Select All, Copy, Cut/Paste, Undo/Redo/Backspace
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            ActionEditKey(
                icon = Icons.Rounded.SelectAll,
                label = "Select All",
                bg = palette.letter,
                fg = palette.onLetter,
                shape = pillShape,
                font = font,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { actions.editKey("select_all") }

            ActionEditKey(
                icon = Icons.Rounded.ContentCopy,
                label = "Copy",
                bg = palette.letter,
                fg = palette.onLetter,
                shape = pillShape,
                font = font,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { actions.editKey("copy") }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                ActionEditKey(
                    icon = Icons.Rounded.ContentCut,
                    label = "Cut",
                    bg = palette.func,
                    fg = palette.onFunc,
                    shape = pillShape,
                    font = font,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { actions.editKey("cut") }

                ActionEditKey(
                    icon = Icons.Rounded.ContentPaste,
                    label = "Paste",
                    bg = palette.func,
                    fg = palette.onFunc,
                    shape = pillShape,
                    font = font,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { actions.editKey("paste") }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                ActionEditKey(
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    label = null,
                    bg = palette.func,
                    fg = palette.onFunc,
                    shape = pillShape,
                    font = font,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { actions.editKey("undo") }

                ActionEditKey(
                    icon = Icons.AutoMirrored.Rounded.Redo,
                    label = null,
                    bg = palette.func,
                    fg = palette.onFunc,
                    shape = pillShape,
                    font = font,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { actions.editKey("redo") }

                RepeatEditKey(
                    icon = Icons.AutoMirrored.Rounded.Backspace,
                    label = null,
                    bg = palette.func,
                    fg = palette.onFunc,
                    shape = pillShape,
                    font = font,
                    modifier = Modifier
                        .weight(1.2f)
                        .fillMaxHeight()
                ) { actions.editKey("backspace") }
            }
        }
    }
}

@Composable
private fun ActionEditKey(
    icon: ImageVector,
    label: String?,
    bg: Color,
    fg: Color,
    shape: Shape,
    font: FontFamily,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(19.dp))
        if (label != null) {
            Text(
                text = label,
                color = fg,
                fontFamily = font,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RepeatEditKey(
    icon: ImageVector,
    label: String?,
    bg: Color,
    fg: Color,
    shape: Shape,
    font: FontFamily,
    modifier: Modifier = Modifier,
    onFire: () -> Unit
) {
    val currentFire by rememberUpdatedState(onFire)
    var pressed by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .clip(shape)
            .background(if (pressed) bg.copy(alpha = 0.72f) else bg)
            .pointerInput(Unit) {
                coroutineScope {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        currentFire()
                        val repeatJob = launch {
                            delay(340L)
                            while (true) {
                                currentFire()
                                delay(58L)
                            }
                        }
                        waitForUpOrCancellation()
                        repeatJob.cancel()
                        pressed = false
                    }
                }
            }
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(22.dp))
        if (label != null) {
            Text(
                text = label,
                color = fg,
                fontFamily = font,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
