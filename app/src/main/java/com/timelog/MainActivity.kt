package com.timelog

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.timelog.data.ThemeMode
import com.timelog.data.db.LogType
import com.timelog.system.DeepLinkExtras
import com.timelog.system.NotificationHelper
import com.timelog.ui.main.MainScreen
import com.timelog.ui.main.MainViewModel
import com.timelog.ui.theme.TimeLogTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureChannels(this)
        handleIntent(intent)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val themeMode = state.settings.themeMode
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            TimeLogTheme(themeMode = themeMode, accent = state.settings.accent) {
                MainScreen(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val editId = intent?.getLongExtra(DeepLinkExtras.EDIT_LOG_ID, -1L) ?: -1L
        if (editId > 0L) {
            intent?.removeExtra(DeepLinkExtras.EDIT_LOG_ID)
            viewModel.openEditById(editId)
            return
        }
        val typeName = intent?.getStringExtra(DeepLinkExtras.OPEN_LOG_TYPE) ?: return
        val type = runCatching { LogType.valueOf(typeName) }.getOrNull() ?: return
        // Sanitize untrusted extras from external callers: strip control chars & cap length; never auto-save.
        val prefillTitle = intent.getStringExtra(DeepLinkExtras.PREFILL_TITLE)
            ?.replace(Regex("[\\p{Cntrl}]"), "")
            ?.trim()
            ?.take(com.timelog.domain.LogDraft.MAX_TITLE_LENGTH)
            ?.ifEmpty { null }
        val prefillTagId = intent.getLongExtra(DeepLinkExtras.PREFILL_TAG_ID, -1L).takeIf { it > 0L }
        intent.removeExtra(DeepLinkExtras.OPEN_LOG_TYPE)
        intent.removeExtra(DeepLinkExtras.PREFILL_TITLE)
        intent.removeExtra(DeepLinkExtras.PREFILL_TAG_ID)
        viewModel.openNewLog(type = type, prefillTitle = prefillTitle, prefillTagId = prefillTagId)
    }
}
