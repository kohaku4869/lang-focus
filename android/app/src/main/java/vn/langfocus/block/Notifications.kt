package vn.langfocus.block

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import vn.langfocus.R
import vn.langfocus.ui.MainActivity

object Notifications {
    private const val CH_STATUS = "status"
    private const val CH_ALERT = "alert"
    private const val ID_BLOCKING = 1
    private const val ID_ALERT = 2

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_STATUS, "Trạng thái chặn", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Hiện khi Lặng đang chặn ứng dụng"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, "Cảnh báo", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Khi Lặng không thể chặn (thiếu quyền VPN, bị VPN khác thay thế)"
            }
        )
    }

    private fun openApp(ctx: Context) = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun base(ctx: Context, channel: String) = Notification.Builder(ctx, channel)
        .setSmallIcon(R.drawable.ic_stat_shield)
        .setContentIntent(openApp(ctx))

    private fun post(ctx: Context, id: Int, n: Notification) = runCatching {
        ctx.getSystemService(NotificationManager::class.java).notify(id, n)
    }

    fun blocking(ctx: Context, apps: Int, reasons: List<String>) = post(
        ctx, ID_BLOCKING,
        base(ctx, CH_STATUS)
            .setContentTitle("Đang chặn $apps ứng dụng")
            .setContentText(reasons.joinToString(" · ").ifEmpty { "Lặng" })
            .setOngoing(true)
            .build(),
    )

    fun cancelBlocking(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).cancel(ID_BLOCKING)

    fun needsConsent(ctx: Context, revoked: Boolean) = post(
        ctx, ID_ALERT,
        base(ctx, CH_ALERT)
            .setContentTitle(if (revoked) "Lặng tạm ngưng chặn" else "Lặng cần quyền VPN để chặn")
            .setContentText(
                if (revoked) "Một VPN khác đang chạy. Tắt VPN đó rồi chạm vào đây để bật lại."
                else "Chạm để cấp quyền và bắt đầu chặn."
            )
            .setAutoCancel(true)
            .build(),
    )

    fun backgroundBlocked(ctx: Context) = post(
        ctx, ID_ALERT,
        base(ctx, CH_ALERT)
            .setContentTitle("Lặng không thể tự bật chặn")
            .setContentText("Hãy cho phép Lặng tự khởi động trong cài đặt. Chạm để mở Lặng.")
            .setAutoCancel(true)
            .build(),
    )

    fun cancelAlert(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).cancel(ID_ALERT)
}
