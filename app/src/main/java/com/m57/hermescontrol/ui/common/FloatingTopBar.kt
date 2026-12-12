package com.m57.hermescontrol.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.m57.hermescontrol.R

/** Diameter of the floating circle buttons and height of the title pill. */
val FloatingControlSize: Dp = 48.dp

/** Background of floating controls: lifted off the transcript, slightly see-through. */
@Composable
fun floatingControlColor(): Color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f)

/**
 * Floating top bar: a round back button, a title pill and round actions that hover
 * over the content instead of sitting on an opaque bar. Content scrolls underneath.
 */
@Composable
internal fun FloatingTopBar(
    title: @Composable () -> Unit,
    navigationIcon: NavIcon?,
    actions: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = rememberHapticClick()
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (val icon = navigationIcon) {
            is NavIcon.Back -> {
                FloatingCircleButton(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    label = stringResource(R.string.content_desc_back),
                    onClick = {
                        haptic()
                        icon.onBack()
                    },
                    modifier = Modifier.testTag("back_button"),
                )
            }

            is NavIcon.Menu -> {
                FloatingCircleButton(
                    imageVector = Icons.Filled.Menu,
                    label = stringResource(R.string.content_desc_open_drawer),
                    onClick = {
                        haptic()
                        icon.onOpen()
                    },
                    modifier = Modifier.testTag("menu_button"),
                )
            }

            null -> {}
        }
        if (navigationIcon != null) Spacer(Modifier.size(8.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            FloatingPill { title() }
        }
        Spacer(Modifier.size(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            actions()
        }
    }
}

/** A round, floating icon button in the style of the floating top bar. */
@Composable
fun FloatingCircleButton(
    imageVector: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HermesTooltip(label) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = floatingControlColor(),
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 6.dp,
            modifier =
                modifier
                    .size(FloatingControlSize)
                    .semantics {
                        contentDescription = label
                        role = Role.Button
                    },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(imageVector = imageVector, contentDescription = null)
            }
        }
    }
}

/** The floating pill that carries the title (for the chat: the bot icon and name). */
@Composable
fun FloatingPill(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = floatingControlColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
        modifier = modifier.heightIn(min = FloatingControlSize),
    ) {
        Box(
            modifier = Modifier.padding(start = 4.dp, end = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            content()
        }
    }
}
