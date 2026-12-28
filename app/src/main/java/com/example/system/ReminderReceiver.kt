package com.example.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.MinamoApp
import com.example.R
import com.example.domain.logic.ReminderSchedulerLogic
import com.example.domain.model.WishStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * リマインド通知の表示と、通知ボタン（買った！／あとで／いらない）の処理を担当する。
 * v6設計：ロック画面プライバシー保護（VISIBILITY_PRIVATE）を有効にする。
 */
class ReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val app = context.applicationContext as? MinamoApp ?: return
    val wishId = intent.getStringExtra(EXTRA_WISH_ID) ?: return

    when (intent.action) {
      ACTION_SHOW_REMINDER -> {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
          try {
            val settings = app.container.settingsRepository.settings.first()
            if (!settings.remindersEnabled) return@launch
            val wish = app.container.wishRepository.getById(wishId) ?: return@launch
            if (!wish.isActive) return@launch
            val reason = ReminderSchedulerLogic.recommendationReason(wish, settings.lifestyle)
            showNotification(context, wish.id, wish.name, reason)
          } finally {
            pending.finish()
          }
        }
      }

      ACTION_BOUGHT, ACTION_LATER, ACTION_UNNEEDED -> {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
          try {
            val wish = app.container.wishRepository.getById(wishId) ?: return@launch
            val settings = app.container.settingsRepository.settings.first()
            val updated = when (intent.action) {
              ACTION_BOUGHT -> wish.copy(status = WishStatus.BOUGHT, remindAt = null)
              ACTION_UNNEEDED -> wish.copy(status = WishStatus.UNNEEDED, remindAt = null)
              else -> {
                val nextAt = ReminderSchedulerLogic.nextRemindAfterDecision(
                  choice = wish.repeat,
                  isHold = true,
                  hour = settings.lifestyle.preferredHour(),
                )
                wish.copy(status = WishStatus.HOLD, remindAt = nextAt)
              }
            }
            app.container.wishRepository.save(updated)
            if (updated.isActive) {
              app.container.alarmScheduler.schedule(updated)
            } else {
              app.container.alarmScheduler.cancel(updated.id)
            }
            NotificationManagerCompat.from(context).cancel(wish.id.hashCode())
          } finally {
            pending.finish()
          }
        }
      }
    }
  }

  private fun showNotification(context: Context, wishId: String, wishName: String, reason: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    ensureChannel(context)

    val openIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(EXTRA_OPEN_WISH_ID, wishId)
    }
    val contentPending = PendingIntent.getActivity(
      context,
      wishId.hashCode(),
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_popup_reminder)
      .setContentTitle(context.getString(R.string.notification_private_title))
      .setContentText(context.getString(R.string.notification_private_text))
      .build()

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_popup_reminder)
      .setContentTitle("「$wishName」を見直してみる？")
      .setContentText(reason)
      .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
      .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
      .setPublicVersion(publicVersion)
      .setContentIntent(contentPending)
      .setAutoCancel(true)
      .addAction(0, context.getString(R.string.action_bought), actionIntent(context, ACTION_BOUGHT, wishId, 1))
      .addAction(0, context.getString(R.string.action_later), actionIntent(context, ACTION_LATER, wishId, 2))
      .addAction(0, context.getString(R.string.action_unneeded), actionIntent(context, ACTION_UNNEEDED, wishId, 3))
      .build()

    NotificationManagerCompat.from(context).notify(wishId.hashCode(), notification)
  }

  private fun actionIntent(context: Context, action: String, wishId: String, salt: Int): PendingIntent {
    val intent = Intent(context, ReminderReceiver::class.java).apply {
      this.action = action
      putExtra(EXTRA_WISH_ID, wishId)
    }
    return PendingIntent.getBroadcast(
      context,
      wishId.hashCode() + salt,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  companion object {
    const val CHANNEL_ID = "minamo_reminders"
    const val ACTION_SHOW_REMINDER = "com.example.action.SHOW_REMINDER"
    const val ACTION_BOUGHT = "com.example.action.BOUGHT"
    const val ACTION_LATER = "com.example.action.LATER"
    const val ACTION_UNNEEDED = "com.example.action.UNNEEDED"
    const val EXTRA_WISH_ID = "wish_id"
    const val EXTRA_WISH_NAME = "wish_name"
    const val EXTRA_OPEN_WISH_ID = "open_wish_id"

    fun ensureChannel(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
          CHANNEL_ID,
          context.getString(R.string.notification_channel_name),
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = context.getString(R.string.notification_channel_description)
          lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
      }
    }
  }
}
