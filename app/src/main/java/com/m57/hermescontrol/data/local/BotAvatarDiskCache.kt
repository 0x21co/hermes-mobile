package com.m57.hermescontrol.data.local

import android.content.Context
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.data.remote.OkHttpProvider
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Bot photos and the bot list kept on disk so the home screen shows them at once after the process was killed.
 * App-private cache file; wiped on logout and free for the system to drop.
 */
object BotAvatarDiskCache {
    @Serializable
    internal data class Snapshot(
        val key: String,
        val installId: String? = null,
        val urls: Map<String, String> = emptyMap(),
        val resolved: Set<String> = emptySet(),
        val profiles: List<ProfileInfo> = emptyList(),
    )

    @Volatile
    private var file: File? = null

    fun init(context: Context) {
        if (file == null) file = File(context.applicationContext.cacheDir, "bot_avatars.json")
    }

    internal fun load(key: String): Snapshot? {
        val target = file?.takeIf { it.isFile } ?: return null
        return try {
            OkHttpProvider.json.decodeFromString(Snapshot.serializer(), target.readText()).takeIf { it.key == key }
        } catch (_: Exception) {
            null
        }
    }

    internal fun save(snapshot: Snapshot) {
        val target = file ?: return
        try {
            target.writeText(OkHttpProvider.json.encodeToString(Snapshot.serializer(), snapshot))
        } catch (_: Exception) {
            // A cache that cannot be written only costs the next cold start a short wait.
        }
    }

    fun clear() {
        file?.delete()
    }
}
