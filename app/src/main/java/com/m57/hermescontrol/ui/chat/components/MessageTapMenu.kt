package com.m57.hermescontrol.ui.chat.components

import android.content.ClipData
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.m57.hermescontrol.R
import com.m57.hermescontrol.applock.Dialog
import com.m57.hermescontrol.applock.DropdownMenu
import kotlinx.coroutines.launch
import com.m57.hermescontrol.ui.common.ExpressiveTextButton as TextButton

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
    var menuOpen by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }

    Box(
        modifier =
            if (enabled && content.isNotBlank()) {
                // Not clickable(): it would merge the bubble's child semantics into one node.
                modifier.pointerInput(Unit) { detectTapGestures(onTap = { menuOpen = true }) }
            } else {
                modifier
            },
    ) {
        block()
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chat_message_copy)) },
                onClick = {
                    menuOpen = false
                    scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, content))) }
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
