package com.m57.hermescontrol.ui.chat.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.m57.hermescontrol.R
import com.m57.hermescontrol.theme.GrokCanvas
import com.m57.hermescontrol.theme.GrokInk
import com.m57.hermescontrol.theme.GrokMuted
import com.m57.hermescontrol.ui.common.ExpressiveTextButton as TextButton

/**
 * Empty-chat entrance: centered agenda title, the existing composer, and
 * three starters that fill the draft. They do not send.
 */
@Composable
fun GrokChatEntrance(
    onStarter: (String) -> Unit,
    modifier: Modifier = Modifier,
    composer: @Composable () -> Unit,
) {
    val canvas = GrokCanvas
    val ink = GrokInk
    val muted = GrokMuted
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(canvas)
                .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.grok_agenda_title),
            color = ink,
            fontSize = 28.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            lineHeight = 34.sp,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .testTag("grok_agenda_title"),
        )
        Spacer(Modifier.height(20.dp))
        composer()
        Spacer(Modifier.height(4.dp))
        GrokStarterRow(
            icon = Icons.Outlined.Image,
            labelRes = R.string.grok_starter_image,
            promptRes = R.string.grok_starter_image_prompt,
            color = muted,
            onStarter = onStarter,
        )
        GrokStarterRow(
            icon = Icons.Outlined.Edit,
            labelRes = R.string.grok_starter_write,
            promptRes = R.string.grok_starter_write_prompt,
            color = muted,
            onStarter = onStarter,
        )
        GrokStarterRow(
            icon = Icons.Outlined.TravelExplore,
            labelRes = R.string.grok_starter_search,
            promptRes = R.string.grok_starter_search_prompt,
            color = muted,
            onStarter = onStarter,
        )
    }
}

@Composable
private fun GrokStarterRow(
    icon: ImageVector,
    @StringRes labelRes: Int,
    @StringRes promptRes: Int,
    color: Color,
    onStarter: (String) -> Unit,
) {
    val prompt = stringResource(promptRes)
    TextButton(
        onClick = { onStarter(prompt) },
        modifier = Modifier.testTag("grok_starter"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(labelRes),
                color = color,
                fontSize = 15.sp,
            )
        }
    }
}
