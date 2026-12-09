package com.m57.hermescontrol.ui.bots

import com.m57.hermescontrol.data.model.BOT_ICON_META_KEY
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.data.model.iconMetadataFor
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BotIconRosterTest {
    @Test
    fun hiddenClaimReservesSlotUntilOwnerDisappearsFromRoster() {
        val claimed = bot("hidden", BotIcon.PAPER_FOLD)
        val hidden =
            claimed.copy(
                ui_meta =
                    claimed.ui_meta.orEmpty() +
                        ("hermes-bots" to buildJsonObject { put("hidden", JsonPrimitive(true)) }),
            )
        val new = ProfileInfo("new")

        assertEquals(new to BotIcon.ORANGE_SPIRAL, nextSeed(listOf(new, hidden)))
        assertEquals(new to BotIcon.PAPER_FOLD, nextSeed(listOf(new)))
    }

    @Test
    fun collisionWinnerIsStableAcrossOrderAndRename() {
        val winner = bot("z", BotIcon.BLUE_WAVE, "a-claim")
        val loser = bot("a", BotIcon.BLUE_WAVE, "z-claim")
        val renamed = winner.copy(name = "renamed", previous_names = listOf("z"), display_name = "New title")

        assertEquals(mapOf(BotIcon.BLUE_WAVE to winner), iconOwners(listOf(loser, winner)))
        assertEquals(mapOf(BotIcon.BLUE_WAVE to renamed), iconOwners(listOf(renamed, loser)))
        assertNull(nextSeed(listOf(renamed, loser)))
    }

    @Test
    fun renamedTargetKeepsItsClaimEvenWhenOldNameIsReused() {
        val original = bot("scout", BotIcon.BLUE_WAVE)
        val renamed = original.copy(name = "scout-new", previous_names = listOf("scout"))
        val replacement = bot("scout", BotIcon.EMERALD_RIBBON, "different-claim")

        assertEquals(renamed, findIconEditTarget(original, listOf(replacement, renamed)))
        assertNull(findIconEditTarget(original, listOf(replacement)))
        assertNull(
            findIconEditTarget(
                original,
                listOf(renamed.copy(ui_meta_revisions = mapOf(BOT_ICON_META_KEY to 2))),
            ),
        )
    }

    @Test
    fun exhaustedPoolDoesNotRecycleAnAssignedIcon() {
        val taken = BotIcon.entries.map { icon -> bot(icon.id, icon) }
        assertNull(nextSeed(taken + ProfileInfo("overflow")))
    }

    private fun bot(
        name: String,
        icon: BotIcon,
        claim: String = "claim",
    ): ProfileInfo {
        val bot = ProfileInfo(name)
        return bot.copy(
            ui_meta = mapOf(BOT_ICON_META_KEY to bot.iconMetadataFor(icon, claim)),
            ui_meta_revisions = mapOf(BOT_ICON_META_KEY to 1),
        )
    }
}
