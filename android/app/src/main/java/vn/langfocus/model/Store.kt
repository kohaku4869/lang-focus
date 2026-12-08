package vn.langfocus.model

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import vn.langfocus.block.Blocker
import java.io.File

/** What the blocker is doing right now (not persisted). */
data class BlockStatus(
    val running: Boolean = false,
    val blockedApps: Int = 0,
    val blockedSites: Int = 0,
    /** Blocking is needed but the user has not granted the VPN permission yet. */
    val needsConsent: Boolean = false,
    /** Another VPN took over, so blocking is paused until the user turns it back on. */
    val revoked: Boolean = false,
)

/** Single source of truth for the config, persisted to filesDir/config.json. */
object Store {
    private lateinit var file: File
    private val _config = MutableStateFlow(Config.DEFAULT)
    private val _status = MutableStateFlow(BlockStatus())
    val config: StateFlow<Config> = _config.asStateFlow()
    val status: StateFlow<BlockStatus> = _status.asStateFlow()

    @Synchronized
    fun init(ctx: Context) {
        if (::file.isInitialized) return
        file = File(ctx.filesDir, "config.json")
        _config.value = runCatching { configFromJson(file.readText()) }.getOrElse {
            Config.DEFAULT.also { save(it) }
        }
    }

    @Synchronized
    private fun save(c: Config) {
        val tmp = File(file.parentFile, "config.json.tmp")
        tmp.writeText(c.toJson())
        tmp.renameTo(file)
    }

    /** Apply a change (throws [LangError] if a rule refuses it), persist, re-sync blocking. */
    fun update(ctx: Context, change: (Config) -> Config) {
        synchronized(this) {
            val next = change(_config.value)
            save(next)
            _config.value = next
        }
        Blocker.sync(ctx)
    }

    /** Silent internal update (e.g. expiring a finished session). */
    @Synchronized
    fun replace(next: Config) {
        save(next)
        _config.value = next
    }

    fun setStatus(change: (BlockStatus) -> BlockStatus) {
        _status.value = change(_status.value)
    }
}
