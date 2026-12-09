package com.m57.hermescontrol.ui.bots

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import androidx.test.filters.SdkSuppress
import com.m57.hermescontrol.R
import com.m57.hermescontrol.data.model.BOT_ICON_META_KEY
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.data.model.iconMetadataFor
import com.m57.hermescontrol.theme.HermesControlTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
@MediumTest
@SdkSuppress(minSdkVersion = 27)
class BotIconPickerDialogTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun occupiedIconNamesOwnerAndCannotBeSelected() {
        val existing = ProfileInfo(name = "scout", display_name = "Scout")
        val owner =
            existing.copy(
                ui_meta = mapOf(BOT_ICON_META_KEY to existing.iconMetadataFor(BotIcon.PAPER_FOLD, "scout-claim")),
            )
        var selection: BotIcon? = null
        compose.activityRule.scenario.onActivity {
            it.setShowWhenLocked(true)
            it.setTurnScreenOn(true)
        }
        compose.setContent {
            HermesControlTheme {
                BotIconPickerDialog(
                    state = BotsUiState(profiles = listOf(owner), iconRosterReady = true),
                    ownName = "new-bot",
                    selected = null,
                    onSelect = { selection = it },
                    onDismiss = {},
                )
            }
        }

        val activity = compose.activity
        compose
            .onNodeWithText(activity.getString(R.string.bots_icon_occupied, "Scout"))
            .assertIsNotEnabled()
        assertNull(selection)

        val bitmap = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
        File(activity.getExternalFilesDir(null), "bot-icon-picker.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }

        compose
            .onNodeWithText(activity.getString(R.string.bots_icon_ultraviolet_gem))
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertEquals(BotIcon.ULTRAVIOLET_GEM, selection)
    }
}
