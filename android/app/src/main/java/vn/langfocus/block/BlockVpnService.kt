package vn.langfocus.block

import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import vn.langfocus.model.Engine
import vn.langfocus.model.Store
import java.io.FileInputStream

/**
 * A local "VPN" that captures ONLY the blocked apps (addAllowedApplication) and
 * throws their packets away, so those apps have no network. Every other app,
 * banking apps included, is not routed through it at all.
 */
class BlockVpnService : VpnService() {
    companion object {
        const val ACTION_APPLY = "vn.langfocus.APPLY"
        const val ACTION_STOP = "vn.langfocus.STOP"
        private const val TICK_MS = 30_000L
    }

    private var tun: ParcelFileDescriptor? = null
    private var current: Set<String> = emptySet()
    private val handler = Handler(Looper.getMainLooper())

    /** While running, re-check every 30 s (session end, schedule boundaries, uninstalled apps). */
    private val tick = object : Runnable {
        override fun run() {
            apply()
            if (tun != null) handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        apply()
        handler.removeCallbacks(tick)
        if (tun != null) handler.postDelayed(tick, TICK_MS)
        return START_STICKY
    }

    private fun apply() {
        val pkgs = Blocker.desiredPackages(this)
        if (pkgs.isEmpty()) {
            shutdown(); stopSelf(); return
        }
        if (pkgs == current && tun != null) return
        val builder = Builder()
            .setSession("Lặng")
            .addAddress("10.111.0.1", 32)
            .addRoute("0.0.0.0", 0)
            .addAddress("fdcf:6c61:6e67::1", 128)
            .addRoute("::", 0)
            .addDnsServer("10.111.0.2")
            .setBlocking(true)
        var added = 0
        for (p in pkgs) {
            try {
                builder.addAllowedApplication(p); added++
            } catch (_: PackageManager.NameNotFoundException) {
            }
        }
        if (added == 0) {
            shutdown(); stopSelf(); return
        }
        val next = try {
            builder.establish()
        } catch (e: Exception) {
            null
        } ?: run {
            // Not prepared any more (consent withdrawn).
            Store.setStatus { it.copy(running = false, needsConsent = true) }
            shutdown(); stopSelf(); return
        }
        val old = tun
        tun = next
        current = pkgs
        old?.close()
        drain(next)
        Store.setStatus { it.copy(running = true, blockedApps = added, needsConsent = false, revoked = false) }
        Notifications.blocking(this, added, Engine.activeRules(Store.config.value).second)
    }

    /** Read and discard everything the blocked apps send. */
    private fun drain(pfd: ParcelFileDescriptor) {
        Thread({
            val buf = ByteArray(32 * 1024)
            try {
                FileInputStream(pfd.fileDescriptor).use { input -> while (input.read(buf) >= 0) { /* drop */ } }
            } catch (_: Exception) {
                // Interface closed.
            }
        }, "lang-drain").apply { isDaemon = true }.start()
    }

    private fun shutdown() {
        handler.removeCallbacks(tick)
        tun?.close()
        tun = null
        current = emptySet()
        Store.setStatus { it.copy(running = false, blockedApps = 0) }
        Notifications.cancelBlocking(this)
    }

    /** The user disconnected us in Settings, or another VPN app took over. */
    override fun onRevoke() {
        val strict = Engine.isLocked(Store.config.value)
        shutdown()
        if (strict && prepare(this) == null) {
            // Still our VPN slot (disconnected from Settings): strict mode reconnects.
            handler.postDelayed({ apply(); if (tun != null) handler.postDelayed(tick, TICK_MS) }, 1500)
            return
        }
        Store.setStatus { it.copy(revoked = true) }
        Notifications.needsConsent(this, revoked = true)
        stopSelf()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }
}
