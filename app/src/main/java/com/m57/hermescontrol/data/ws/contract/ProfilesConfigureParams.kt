package com.m57.hermescontrol.data.ws.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * `profiles.configure` params for the sections the app writes: `ui_meta` and the bot `soul`.
 * `profile` is not a field: WsProfileParams injects it when the method is profile scoped.
 */
@Serializable
data class ProfilesConfigureParams(
    @SerialName("name") val name: String? = null,
    @SerialName("ui_meta") val uiMeta: JsonObject? = null,
    @SerialName("soul") val soul: String? = null,
    @SerialName("ui_meta_expected_revisions") val uiMetaExpectedRevisions: Map<String, Int>? = null,
)

/**
 * `profiles.get_asset` params. `data` on the result is a data URL when the server has an avatar.
 * `profiles.set_asset` stores or clears that image.
 */
@Serializable
data class ProfilesGetAssetParams(
    @SerialName("profile") val profile: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("asset") val asset: String? = null,
)

@Serializable
data class ProfilesGetAssetResult(
    val found: Boolean = false,
    val mime: String? = null,
    val size: Int? = null,
    val data: String? = null,
)

@Serializable
data class ProfilesSetAssetParams(
    @SerialName("name") val name: String,
    @SerialName("asset") val asset: String = "avatar",
    @SerialName("data") val data: String? = null,
    @SerialName("clear") val clear: Boolean? = null,
)
