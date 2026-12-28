package com.example.system

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.MinamoApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * v6設計：以下の5つの OS イベントで Room からアラームを全件張り直す。
 * - BOOT_COMPLETED（再起動）
 * - MY_PACKAGE_REPLACED（アプリ更新）
 * - TIME_SET（時刻変更）
 * - TIMEZONE_CHANGED（タイムゾーン変更）
 * - ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED（正確アラーム権限変化）
 */
class RescheduleReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    val supported = setOf(
      Intent.ACTION_BOOT_COMPLETED,
      Intent.ACTION_MY_PACKAGE_REPLACED,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED,
      AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
    )
    if (action !in supported) return

    val app = context.applicationContext as? MinamoApp ?: return
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val settings = app.container.settingsRepository.settings.first()
        val wishes = app.container.wishRepository.listScheduled()
        app.container.alarmScheduler.rescheduleAll(wishes, settings.remindersEnabled)
      } finally {
        pending.finish()
      }
    }
  }
}
