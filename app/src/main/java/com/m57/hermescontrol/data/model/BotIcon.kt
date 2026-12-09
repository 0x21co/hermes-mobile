package com.m57.hermescontrol.data.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class BotIcon(
    val id: String,
) {
    PAPER_FOLD("paper-fold"),
    ORANGE_SPIRAL("orange-spiral"),
    EMERALD_RIBBON("emerald-ribbon"),
    YELLOW_STAR("yellow-star"),
    BLUE_WAVE("blue-wave"),
    ULTRAVIOLET_GEM("ultraviolet-gem"),
}

internal const val BOT_ICON_META_KEY = "hermes-mobile"

internal val ProfileInfo.iconMetadata: JsonObject?
    get() = ui_meta?.get(BOT_ICON_META_KEY) as? JsonObject

internal val ProfileInfo.storedIcon: BotIcon?
    get() {
        val id = (iconMetadata?.get("icon_id") as? JsonPrimitive)?.contentOrNull
        return BotIcon.entries.firstOrNull { it.id == id }
    }

internal val ProfileInfo.iconClaim: String?
    get() = (iconMetadata?.get("icon_claim") as? JsonPrimitive)?.contentOrNull

internal val ProfileInfo.iconRevision: Int
    get() = ui_meta_revisions?.get(BOT_ICON_META_KEY) ?: 0

internal fun ProfileInfo.iconMetadataFor(
    icon: BotIcon,
    claim: String,
): JsonObject =
    JsonObject(
        iconMetadata.orEmpty() + mapOf("icon_id" to JsonPrimitive(icon.id), "icon_claim" to JsonPrimitive(claim)),
    )
