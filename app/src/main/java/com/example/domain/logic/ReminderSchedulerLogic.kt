package com.example.domain.logic

import com.example.domain.model.LifestyleProfile
import com.example.domain.model.LimitedKind
import com.example.domain.model.RepeatCycle
import com.example.domain.model.Wish
import java.util.Calendar
import kotlin.math.ceil

/** 「いつ思い出す？」3択候補 */
data class ReminderChoice(
  val id: String,
  val label: String,
  val subLabel: String,
  val remindAtMillis: Long,
  val reason: String,
)

/**
 * リマインド候補日（期限3日前・給料日・週末）と、ホームの吹き出しおすすめ理由を計算する。
 */
object ReminderSchedulerLogic {
  private const val DAY_MS = 86_400_000L

  fun buildQuickChoices(
    lifestyle: LifestyleProfile,
    limitedUntil: Long? = null,
    nowMillis: Long = System.currentTimeMillis(),
  ): List<ReminderChoice> {
    val hour = lifestyle.preferredHour()
    val choices = mutableListOf<ReminderChoice>()

    // 1. 期限があるなら3日前（過ぎていれば翌日）
    val firstMillis = if (limitedUntil != null && limitedUntil > nowMillis + DAY_MS) {
      val threeDaysBefore = atHour(limitedUntil - 3 * DAY_MS, hour)
      if (threeDaysBefore > nowMillis) threeDaysBefore else nextDayAt(nowMillis, 1, hour)
    } else {
      nextDayAt(nowMillis, 3, hour)
    }
    choices += ReminderChoice(
      id = "soon",
      label = if (limitedUntil != null) "期限の3日前" else "3日後に見直す",
      subLabel = formatShortDate(firstMillis),
      remindAtMillis = firstMillis,
      reason = if (limitedUntil != null) "終わる前に、もう一度チェックできます。" else "少し時間をおいて、まだ欲しいか確かめます。",
    )

    // 2. 次の給料日（+1日か当日）
    val paydayMillis = nextDayOfMonth(lifestyle.paydayNumber(), hour, nowMillis)
    choices += ReminderChoice(
      id = "payday",
      label = "給料日（${lifestyle.payday}）",
      subLabel = formatShortDate(paydayMillis),
      remindAtMillis = paydayMillis,
      reason = "お給料日（${lifestyle.payday}）に合わせて落ち着いて考えられます。",
    )

    // 3. 今度の週末（土曜日）
    val weekendMillis = nextSaturday(hour, nowMillis)
    choices += ReminderChoice(
      id = "weekend",
      label = "今度の週末",
      subLabel = formatShortDate(weekendMillis),
      remindAtMillis = weekendMillis,
      reason = "時間に余裕のある週末にゆっくり見直せます。",
    )

    return choices
  }

  /** スヌーズ・繰り返しの次回リマインド時刻 */
  fun nextRemindAfterDecision(
    choice: RepeatCycle,
    isHold: Boolean,
    nowMillis: Long = System.currentTimeMillis(),
    hour: Int = 20,
  ): Long {
    if (isHold) return nextDayAt(nowMillis, 1, hour)
    return when (choice) {
      RepeatCycle.DAILY -> nextDayAt(nowMillis, 1, hour)
      RepeatCycle.WEEKLY -> nextDayAt(nowMillis, 7, hour)
      RepeatCycle.MONTHLY -> addMonths(nowMillis, 1, hour)
      RepeatCycle.NONE -> nextDayAt(nowMillis, 3, hour)
    }
  }

  /** ホームの吹き出しや通知に出すおすすめ理由 */
  fun recommendationReason(
    wish: Wish,
    lifestyle: LifestyleProfile,
    nowMillis: Long = System.currentTimeMillis(),
  ): String {
    // 1. 期間限定が近い
    wish.limitedUntil?.let { until ->
      val daysLeft = ceil((until - nowMillis).toDouble() / DAY_MS).toInt()
      if (daysLeft in 0..7) {
        val whenText = if (daysLeft <= 0) "今日まで！" else "あと${daysLeft}日"
        return when (wish.limitedKind) {
          LimitedKind.COLLAB -> "コラボグッズの販売、$whenText だよ！"
          LimitedKind.SALE -> "セール終了まで $whenText。お得なうちに確認しよう。"
          else -> "期間限定の終了まで $whenText です。"
        }
      }
    }

    // 2. 高額 × 給料日
    val price = wish.price ?: 0L
    if (price >= 10_000L) {
      val nextPayday = nextDayOfMonth(lifestyle.paydayNumber(), lifestyle.preferredHour(), nowMillis)
      val daysUntil = ((nextPayday - nowMillis) / DAY_MS).toInt().coerceAtLeast(0)
      return if (daysUntil <= 10) {
        "お高めなので、お給料日まであと${daysUntil}日。入ったら考えよう！"
      } else {
        "お高めなので、次のお給料日（${lifestyle.payday}）に見直すのがおすすめ。"
      }
    }

    if (price >= 5_000L) {
      return "ちょっとお高めのこれ、次のタイミングでご褒美にどう？"
    }

    // 3. よく見るジャンル / 経過日数
    if (lifestyle.favoriteGenres.contains(wish.category)) {
      return "よく見る「${wish.category}」のアイテム。まだ気になってる？"
    }

    val daysPassed = ((nowMillis - wish.createdAt) / DAY_MS).toInt()
    if (daysPassed >= 1) {
      return "保存してから${daysPassed}日。まだ欲しい気持ち、続いてる？"
    }

    return wish.reminderReason ?: "あとで見直す候補に入っています。"
  }

  fun formatShortDate(millis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    val month = cal.get(Calendar.MONTH) + 1
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val min = cal.get(Calendar.MINUTE)
    return String.format("%d/%d %02d:%02d", month, day, hour, min)
  }

  private fun atHour(baseMillis: Long, hour: Int): Long =
    Calendar.getInstance().apply {
      timeInMillis = baseMillis
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

  private fun nextDayAt(nowMillis: Long, daysToAdd: Int, hour: Int): Long =
    Calendar.getInstance().apply {
      timeInMillis = nowMillis
      add(Calendar.DAY_OF_YEAR, daysToAdd)
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

  private fun addMonths(nowMillis: Long, months: Int, hour: Int): Long =
    Calendar.getInstance().apply {
      timeInMillis = nowMillis
      add(Calendar.MONTH, months)
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

  private fun nextDayOfMonth(day: Int, hour: Int, nowMillis: Long): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val maxThisMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val candidate = Calendar.getInstance().apply {
      timeInMillis = nowMillis
      set(Calendar.DAY_OF_MONTH, day.coerceAtMost(maxThisMonth))
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    if (candidate.timeInMillis <= nowMillis) {
      candidate.add(Calendar.MONTH, 1)
      val maxNext = candidate.getActualMaximum(Calendar.DAY_OF_MONTH)
      candidate.set(Calendar.DAY_OF_MONTH, day.coerceAtMost(maxNext))
    }
    return candidate.timeInMillis
  }

  private fun nextSaturday(hour: Int, nowMillis: Long): Long {
    val cal = Calendar.getInstance().apply {
      timeInMillis = nowMillis
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    var diff = Calendar.SATURDAY - cal.get(Calendar.DAY_OF_WEEK)
    if (diff <= 0 || cal.timeInMillis + diff * DAY_MS <= nowMillis) {
      diff += 7
    }
    cal.add(Calendar.DAY_OF_YEAR, diff)
    return cal.timeInMillis
  }
}
