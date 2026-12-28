package com.example.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.domain.model.Wish

/**
 * AlarmManager によるリマインド予約・解除。
 * v6設計：Android 12+ で正確なアラームが未許可なら setWindow で安全に代替する。
 */
class ReminderAlarmScheduler(private val context: Context) {
  private val alarmManager: AlarmManager?
    get() = context.getSystemService(AlarmManager::class.java)

  fun canScheduleExact(): Boolean {
    val manager = alarmManager ?: return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      manager.canScheduleExactAlarms()
    } else {
      true
    }
  }

  fun schedule(wish: Wish) {
    val triggerAt = wish.remindAt ?: return
    if (!wish.isActive || triggerAt <= System.currentTimeMillis()) return

    val manager = alarmManager ?: return
    val pendingIntent = buildPendingIntent(wish.id, wish.name)

    try {
      if (canScheduleExact()) {
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
      } else {
        manager.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, WINDOW_LENGTH_MS, pendingIntent)
      }
    } catch (_: SecurityException) {
      manager.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, WINDOW_LENGTH_MS, pendingIntent)
    }
  }

  fun cancel(wishId: String) {
    val manager = alarmManager ?: return
    val intent = Intent(context, ReminderReceiver::class.java)
    val pendingIntent = PendingIntent.getBroadcast(
      context,
      wishId.hashCode(),
      intent,
      PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    )
    if (pendingIntent != null) {
      manager.cancel(pendingIntent)
      pendingIntent.cancel()
    }
  }

  fun rescheduleAll(wishes: List<Wish>, enabled: Boolean) {
    for (wish in wishes) {
      if (enabled && wish.isActive && wish.remindAt != null) {
        schedule(wish)
      } else {
        cancel(wish.id)
      }
    }
  }

  private fun buildPendingIntent(wishId: String, wishName: String): PendingIntent {
    val intent = Intent(context, ReminderReceiver::class.java).apply {
      action = ReminderReceiver.ACTION_SHOW_REMINDER
      putExtra(ReminderReceiver.EXTRA_WISH_ID, wishId)
      putExtra(ReminderReceiver.EXTRA_WISH_NAME, wishName)
    }
    return PendingIntent.getBroadcast(
      context,
      wishId.hashCode(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  companion object {
    private const val WINDOW_LENGTH_MS = 10 * 60 * 1000L // 10分幅の代替ウィンドウ
  }
}
