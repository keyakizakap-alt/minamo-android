package com.example.ui.screens.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.MinamoUiState
import com.example.ui.components.PageHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
  uiState: MinamoUiState,
  canScheduleExactAlarms: Boolean,
  onGoDiagnosis: () -> Unit,
  onSetRemindersEnabled: (Boolean) -> Unit,
  onSetHidePrices: (Boolean) -> Unit,
  onSetScreenLockPrivacy: (Boolean) -> Unit,
  onRunImageGc: () -> Unit,
  onExportJson: suspend () -> String,
  onDeleteAll: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var confirmDeleteAll by remember { mutableStateOf(false) }

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    onSetRemindersEnabled(granted)
  }

  val exportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
  ) { uri: Uri? ->
    if (uri != null) {
      scope.launch {
        val json = onExportJson()
        withContext(Dispatchers.IO) {
          context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(json.toByteArray(Charsets.UTF_8))
          }
        }
      }
    }
  }

  val lifestyle = uiState.settings.lifestyle

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      PageHeader(
        eyebrow = "JUST THE WAY YOU LIKE",
        title = "わたしに合う、使い方。",
        subtitle = "通知・プライバシー・データ管理（すべて端末内で完結）。",
      )
    }

    // 生活スタイル
    item {
      SettingsPanel(title = "生活スタイル", icon = Icons.Outlined.AutoAwesome) {
        Text(
          text = "給料日：${lifestyle.payday} ／ 時間帯：${lifestyle.reminderTime}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "よく見るジャンル：${lifestyle.favoriteGenres.joinToString("・").ifEmpty { "未選択" }}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
          onClick = onGoDiagnosis,
          modifier = Modifier.testTag("settings_diagnosis_button"),
        ) {
          Text("5つの質問を見直す")
        }
      }
    }

    // 通知とアラーム
    item {
      SettingsPanel(title = "お知らせ・アラーム", icon = Icons.Outlined.Notifications) {
        ToggleRow(
          title = "リマインド通知",
          description = "ロック画面では商品名を伏せて通知（VISIBILITY_PRIVATE）。",
          checked = uiState.settings.remindersEnabled,
          onCheckedChange = { enabled ->
            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              onSetRemindersEnabled(enabled)
            }
          },
          tag = "settings_reminders_switch",
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = if (canScheduleExactAlarms) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.Outlined.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (canScheduleExactAlarms) "正確なアラーム：許可済み" else "正確なアラーム：未許可（10分幅で代替中）",
                  style = MaterialTheme.typography.labelLarge,
                )
                Text(
                  text = "再起動・時刻変更・権限変更の5イベントで自動再予約します。",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (!canScheduleExactAlarms) {
                TextButton(
                  onClick = {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    runCatching { context.startActivity(intent) }
                  },
                ) {
                  Text("設定")
                }
              }
            }
          }
        }
      }
    }

    // プライバシーと表示（v6設計）
    item {
      SettingsPanel(title = "プライバシーと表示", icon = Icons.Outlined.Security) {
        ToggleRow(
          title = "アプリ履歴を隠す（FLAG_SECURE）",
          description = "アプリ切替画面でのプレビュー表示とスクショを防止します。",
          checked = uiState.settings.screenLockPrivacy,
          onCheckedChange = onSetScreenLockPrivacy,
          tag = "settings_flag_secure_switch",
        )
        ToggleRow(
          title = "価格を隠す",
          description = "一覧やジャッジ画面で金額を「••••」表示にします。",
          checked = uiState.settings.hidePrices,
          onCheckedChange = onSetHidePrices,
          tag = "settings_hide_prices_switch",
        )
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(
              text = "MVP は端末内完結（Room + ML Kit 日本語OCR）。画像や欲しいもの一覧は外部サーバーへ送信されません。",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    // データ管理（JSON書き出し・画像GC・全削除）
    item {
      SettingsPanel(title = "データ管理", icon = Icons.Outlined.Download) {
        Text(
          text = "保存済み：${uiState.wishes.size}こ（主キー UUID・論理削除対応）",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { exportLauncher.launch("minamo-wishes.json") },
            modifier = Modifier
              .weight(1f)
              .testTag("settings_export_button"),
          ) {
            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("JSON書出")
          }
          OutlinedButton(
            onClick = onRunImageGc,
            modifier = Modifier
              .weight(1f)
              .testTag("settings_gc_button"),
          ) {
            Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("画像掃除")
          }
        }
        TextButton(
          onClick = { confirmDeleteAll = true },
          modifier = Modifier.testTag("settings_delete_all_button"),
        ) {
          Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("すべてのデータを削除", color = MaterialTheme.colorScheme.error)
        }
      }
    }
  }

  if (confirmDeleteAll) {
    AlertDialog(
      onDismissRequest = { confirmDeleteAll = false },
      title = { Text("すべてのデータを削除しますか？") },
      text = { Text("保存されている欲しいもの・画像・予約中のアラームが端末から完全に消えます。") },
      confirmButton = {
        TextButton(
          onClick = {
            confirmDeleteAll = false
            onDeleteAll()
          },
        ) {
          Text("削除する", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmDeleteAll = false }) {
          Text("キャンセル")
        }
      },
    )
  }
}

@Composable
private fun SettingsPanel(
  title: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  content: @Composable () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium)
      }
      content()
    }
  }
}

@Composable
private fun ToggleRow(
  title: String,
  description: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  tag: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, style = MaterialTheme.typography.bodyMedium)
      Text(text = description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(tag),
    )
  }
}
