package de.loewe.remote

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import de.loewe.remote.ui.LoeweRemoteApp
import de.loewe.remote.ui.state.LoeweRemoteViewModel
import de.loewe.remote.ui.state.LoeweRemoteViewModelFactory
import de.loewe.remote.ui.theme.LoeweRemoteTheme

class MainActivity : ComponentActivity() {

    private lateinit var remoteViewModel: LoeweRemoteViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        de.loewe.remote.data.diagnostics.LoeweDiagnosticCrashCollector.install(applicationContext)
        remoteViewModel = ViewModelProvider(
            this,
            LoeweRemoteViewModelFactory(applicationContext),
        )[LoeweRemoteViewModel::class.java]
        handleShareIntent(intent)
        handleWidgetLaunchIntent(intent)
        handleVoiceOrDeepLinkIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            LoeweRemoteTheme {
                LoeweRemoteApp(viewModel = remoteViewModel)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
        handleWidgetLaunchIntent(intent)
        handleVoiceOrDeepLinkIntent(intent)
    }

    private fun handleVoiceOrDeepLinkIntent(intent: android.content.Intent?) {
        if (intent == null || !::remoteViewModel.isInitialized) return
        // 1. System-Sprachsuche (MEDIA_PLAY_FROM_SEARCH)
        if (intent.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            val query = intent.getStringExtra(android.app.SearchManager.QUERY)?.trim().orEmpty()
            if (query.isNotBlank()) {
                remoteViewModel.executeVoiceCommand(query)
            }
            return
        }
        // 2. App Actions / Shortcuts Deep-Link (loewebuddy://voice?q=..., loewebuddy://drplus?q=..., loewebuddy://dlna?q=..., loewebuddy://feature?name=...)
        val uri = intent.data ?: return
        if (!uri.scheme.equals("loewebuddy", ignoreCase = true)) return
        val host = uri.host.orEmpty().lowercase()
        val q = uri.getQueryParameter("q")?.trim().orEmpty()
        val feature = uri.getQueryParameter("name")?.trim().orEmpty()
        when (host) {
            "voice" -> {
                if (q.isNotBlank()) {
                    remoteViewModel.executeVoiceCommand(q)
                } else {
                    remoteViewModel.requestWidgetLaunchTarget("VOICE")
                }
            }
            "drplus" -> {
                if (q.isNotBlank()) {
                    remoteViewModel.executeVoiceCommand("DR+ Suche $q")
                } else {
                    remoteViewModel.requestWidgetLaunchTarget("TIMERS")
                }
            }
            "dlna" -> {
                if (q.isNotBlank()) {
                    remoteViewModel.executeVoiceCommand("DLNA Suche $q")
                } else {
                    remoteViewModel.requestWidgetLaunchTarget("DLNA_SEARCH")
                }
            }
            "feature" -> {
                val lower = feature.lowercase()
                when {
                    lower.contains("dr+") || lower.contains("archiv") || lower.contains("timer") ->
                        remoteViewModel.requestWidgetLaunchTarget("TIMERS")
                    lower.contains("dlna") || lower.contains("stream") || lower.contains("media") ->
                        remoteViewModel.requestWidgetLaunchTarget("DLNA_SEARCH")
                    lower.contains("epg") || lower.contains("programm") ->
                        remoteViewModel.requestWidgetLaunchTarget("EPG")
                    feature.isNotBlank() -> remoteViewModel.executeVoiceCommand(feature)
                    else -> remoteViewModel.requestWidgetLaunchTarget("VOICE")
                }
            }
        }
    }

    private fun handleWidgetLaunchIntent(intent: android.content.Intent?) {
        val target = intent?.getStringExtra(de.loewe.remote.widget.LoeweBuddyWidgetReceiver.EXTRA_WIDGET_OPEN_TARGET)
            ?.trim()
            ?.takeIf { it.isNotBlank() } ?: return
        if (::remoteViewModel.isInitialized) {
            remoteViewModel.requestWidgetLaunchTarget(target)
        }
    }

    private fun handleShareIntent(intent: android.content.Intent?) {
        if (intent?.action != android.content.Intent.ACTION_SEND) return
        val text = intent.getStringExtra(android.content.Intent.EXTRA_TEXT)
        val subject = intent.getStringExtra(android.content.Intent.EXTRA_SUBJECT)
        if (!text.isNullOrBlank() && ::remoteViewModel.isInitialized) {
            remoteViewModel.handleIncomingSharedText(sharedText = text, sharedSubject = subject)
        }
    }

    /**
     * Wenn die App geöffnet ist (und kein lokaler Handy-Videoplayer im Vordergrund läuft),
     * regeln die Hardware-Lautstärketasten des Smartphones direkt die TV-Lautstärke.
     */
    private fun shouldInterceptHardwareVolumeKey(): Boolean {
        if (!::remoteViewModel.isInitialized) return false
        val state = remoteViewModel.uiState.value
        return state.activeStream == null &&
            state.oledYouTubeVideo == null &&
            (state.canControlTv || state.selectedDlnaRenderer != null)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            shouldInterceptHardwareVolumeKey()
        ) {
            remoteViewModel.handleHardwareVolumeKey(isUp = keyCode == KeyEvent.KEYCODE_VOLUME_UP)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            shouldInterceptHardwareVolumeKey()
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }
}
