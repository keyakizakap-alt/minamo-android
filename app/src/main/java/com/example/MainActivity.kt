package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.system.ReminderReceiver
import com.example.ui.MinamoViewModel
import com.example.ui.navigation.MinamoAppScaffold
import com.example.ui.theme.MinamoTheme

class MainActivity : ComponentActivity() {
  private val viewModel: MinamoViewModel by viewModels {
    val container = (application as MinamoApp).container
    MinamoViewModel.factory(container)
  }

  private var pendingWishId by mutableStateOf<String?>(null)
  private var pendingSharedImport by mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    handleIncomingIntent(intent)

    setContent {
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()

      // v6設計：プライバシー設定オン時にタスク履歴プレビューを隠す（FLAG_SECURE）
      LaunchedEffect(uiState.settings.screenLockPrivacy) {
        if (uiState.settings.screenLockPrivacy) {
          window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
          window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
      }

      MinamoTheme {
        MinamoAppScaffold(
          uiState = uiState,
          viewModel = viewModel,
          pendingRouteWishId = pendingWishId,
          pendingSharedNavigateToImport = pendingSharedImport,
          onConsumeDeepLink = { pendingWishId = null },
          onConsumeSharedImport = { pendingSharedImport = false },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIncomingIntent(intent)
  }

  private fun handleIncomingIntent(intent: Intent?) {
    if (intent == null) return

    // 1. 通知タップからのディープリンク
    val openWishId = intent.getStringExtra(ReminderReceiver.EXTRA_OPEN_WISH_ID)
    if (!openWishId.isNullOrBlank()) {
      pendingWishId = openWishId
      return
    }

    // 2. 他アプリからのスクショ共有（ACTION_SEND / ACTION_SEND_MULTIPLE）
    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
    when (intent.action) {
      Intent.ACTION_SEND -> {
        val uri = extractSingleStreamUri(intent)
        if (uri != null) {
          viewModel.importScreenshots(listOf(uri), sharedText)
          pendingSharedImport = true
        }
      }

      Intent.ACTION_SEND_MULTIPLE -> {
        val uris = extractMultipleStreamUris(intent)
        if (uris.isNotEmpty()) {
          viewModel.importScreenshots(uris, sharedText)
          pendingSharedImport = true
        }
      }
    }
  }

  private fun extractSingleStreamUri(intent: Intent): Uri? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
    } else {
      @Suppress("DEPRECATION")
      intent.getParcelableExtra(Intent.EXTRA_STREAM)
    }

  private fun extractMultipleStreamUris(intent: Intent): List<Uri> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
    } else {
      @Suppress("DEPRECATION")
      intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
    }
}
