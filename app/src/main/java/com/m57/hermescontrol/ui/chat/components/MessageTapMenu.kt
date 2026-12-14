package com.m57.hermescontrol.ui.chat.components

import android.content.ClipData
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.m57.hermescontrol.R
import com.m57.hermescontrol.applock.Dialog
import com.m57.hermescontrol.applock.Popup
import com.m57.hermescontrol.ui.common.rememberHapticClick
import kotlinx.coroutines.launch
import com.m57.hermescontrol.ui.common.ExpressiveTextButton as TextButton

/**
 * The part of the window the message menu may use, in window pixels. The chat list sets it to the visible
 * transcript, so the menu never lands on the floating header or on the composer.
 */
val LocalMessageMenuArea = compositionLocalOf<MutableState<Rect?>?> { null }

/**
 * Places the menu next to the tap and keeps it inside [area] (or the window when no area is known):
 * below the tap when it fits, above otherwise.
 */
internal class MessageMenuPositionProvider(
    private val tap: IntOffset,
    private val area: Rect?,
    private val margin: Int,
    private val gap: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val left = (area?.left ?: 0f).toInt() + margin
        val right = (area?.right ?: windowSize.width.toFloat()).toInt() - margin
        val top = (area?.top ?: 0f).toInt() + margin
        val bottom = (area?.bottom ?: windowSize.height.toFloat()).toInt() - margin
        val tapX = anchorBounds.left + tap.x
        val tapY = anchorBounds.top + tap.y
        val x = (tapX - popupContentSize.width / 2).coerceIn(left, maxOf(left, right - popupContentSize.width))
        val below = tapY + gap
        val y =
            if (below + popupContentSize.height <= bottom) below else tapY - gap - popupContentSize.height
        return IntOffset(x, y.coerceIn(top, maxOf(top, bottom - popupContentSize.height)))
    }
}

/**
 * Tapping a message opens a small menu: copy the whole message at once, or open it in a
 * selection view to copy single passages. [content] is the raw message text.
 */
@Composable
fun MessageTapMenu(
    content: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    block: @Composable () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHapticClick()
    val area = LocalMessageMenuArea.current?.value
    val density = LocalDensity.current
    var menuOpen by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var tap by remember { mutableStateOf(IntOffset.Zero) }

    Box(
        modifier =
            if (enabled && content.isNotBlank()) {
                // Not clickable(): it would merge the bubble's child semantics into one node.
                modifier.pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            tap = IntOffset(it.x.toInt(), it.y.toInt())
                            haptic()
                            menuOpen = true
                        },
                    )
                }
            } else {
                modifier
            },
    ) {
        block()
        if (menuOpen) {
            val provider =
                remember(tap, area, density) {
                    MessageMenuPositionProvider(
                        tap = tap,
                        area = area,
                        margin = with(density) { 12.dp.roundToPx() },
                        gap = with(density) { 8.dp.roundToPx() },
                    )
                }
            Popup(
                popupPositionProvider = provider,
                onDismissRequest = { menuOpen = false },
                properties = PopupProperties(focusable = true),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 3.dp,
                    shadowElevation = 6.dp,
                ) {
                    Column(modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = 8.dp)) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_message_copy)) },
                            onClick = {
                                menuOpen = false
                                scope.launch {
                                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, content)))
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_message_select_text)) },
                            onClick = {
                                menuOpen = false
                                selecting = true
                            },
                        )
                    }
                }
            }
        }
    }

    if (selecting) {
        Dialog(onDismissRequest = { selecting = false }) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SelectionContainer(
                        modifier =
                            Modifier
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState()),
                    ) {
                        Text(text = content, style = MaterialTheme.typography.bodyMedium)
                    }
                    TextButton(
                        onClick = { selecting = false },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }
}

/** Reports the visible part of the transcript (below [topInsetPx], above the composer) to the message menus. */
fun Modifier.reportMessageMenuArea(
    area: MutableState<Rect?>,
    topInsetPx: Float,
): Modifier =
    onGloballyPositioned {
        val bounds = it.boundsInWindow()
        area.value = Rect(bounds.left, bounds.top + topInsetPx, bounds.right, bounds.bottom)
    }
