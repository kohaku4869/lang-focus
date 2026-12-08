package vn.langfocus.block

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import vn.langfocus.model.Engine
import vn.langfocus.model.Rules
import vn.langfocus.model.Store

/** Decides what must be blocked and makes the VPN service match it. */
object Blocker {

    /** Website blocking needs a per-VPN HTTP proxy, available from Android 10. */
    val webSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /**
     * What must be blocked right now: installed apps, and websites (empty if unsupported).
     * Also expires a finished session and re-arms the wake-up alarm.
     */
    fun desired(ctx: Context): Rules {
        Store.init(ctx)
        Engine.expireSession(Store.config.value)?.let { Store.replace(it) }
        val config = Store.config.value
        scheduleWake(ctx, Engine.nextTransition(config))
        val pm = ctx.packageManager
        val rules = Engine.activeRules(config)
        return rules.copy(
            packages = rules.packages.filter { it != ctx.packageName && isInstalled(pm, it) }.toSet(),
            domains = if (webSupported) rules.domains else emptySet(),
        )
    }

    /** Start, update or stop blocking. Safe to call from UI, alarms and boot. */
    fun sync(ctx: Context) {
        val rules = desired(ctx)
        if (rules.packages.isEmpty() && rules.domains.isEmpty()) {
            Store.setStatus { it.copy(needsConsent = false) }
            if (Store.status.value.running) startService(ctx, BlockVpnService.ACTION_STOP)
            return
        }
        if (VpnService.prepare(ctx) != null) {
            // Consent missing (first run, or another VPN replaced ours).
            Store.setStatus { it.copy(needsConsent = true, running = false) }
            Notifications.needsConsent(ctx, Store.status.value.revoked)
            return
        }
        Store.setStatus { it.copy(needsConsent = false, revoked = false) }
        Notifications.cancelAlert(ctx)
        startService(ctx, BlockVpnService.ACTION_APPLY)
    }

    private fun startService(ctx: Context, action: String) {
        try {
            ctx.startService(Intent(ctx, BlockVpnService::class.java).setAction(action))
        } catch (e: IllegalStateException) {
            // Background start refused (HyperOS without autostart). The next alarm or app open retries.
            Notifications.backgroundBlocked(ctx)
        }
    }

    private fun isInstalled(pm: PackageManager, pkg: String) =
        try {
            pm.getApplicationInfo(pkg, 0); true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }

    private fun scheduleWake(ctx: Context, atSec: Long?) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            ctx, 0, Intent(ctx, WakeReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (atSec == null) {
            am.cancel(pi); return
        }
        val at = atSec * 1000 + 1000
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }
}
