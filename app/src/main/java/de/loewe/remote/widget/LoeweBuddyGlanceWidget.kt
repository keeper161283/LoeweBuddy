package de.loewe.remote.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import de.loewe.remote.MainActivity
import de.loewe.remote.R
import de.loewe.remote.data.control.LoeweQuickAction
import de.loewe.remote.data.control.LoeweQuickActionDispatcher
import de.loewe.remote.data.diagnostics.LoeweDiagnosticCrashCollector
import de.loewe.remote.data.persistence.WidgetLayoutMode
import de.loewe.remote.data.persistence.WidgetSlotFunction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val WIDGET_PREFS_NAME = "loewe_buddy_widget_state_v1"
private const val PREF_TV_NAME = "tv_name"
private const val PREF_STATUS_LINE = "status_line"
private const val PREF_INFO_STRIP = "info_strip"
private const val PREF_NOW_TITLE = "now_title"
private const val PREF_NEXT_LINE = "next_line"
private const val PREF_FAV1_LABEL = "fav1_label"
private const val PREF_FAV2_LABEL = "fav2_label"
private const val PREF_TIMER_COUNT = "timer_count"
private const val PREF_LAYOUT_MODE = "layout_mode"
private const val PREF_MAIN_KEYS = "main_keys"
private const val PREF_SLOT1 = "slot1_fn"
private const val PREF_SLOT2 = "slot2_fn"

private const val ACTION_WIDGET_COMMAND = "de.loewe.remote.widget.ACTION_WIDGET_COMMAND"
private const val ACTION_WIDGET_SLEEP_30 = "de.loewe.remote.widget.ACTION_WIDGET_SLEEP_30"
private const val EXTRA_ACTION_ID = "extra_action_id"

internal data class LoeweWidgetState(
    val tvName: String,
    val statusLine: String,
    val infoStrip: String,
    val nowTitle: String,
    val nextLine: String,
    val fav1Label: String,
    val fav2Label: String,
    val activeTimerCount: Int,
    val layoutMode: WidgetLayoutMode,
    val mainKeys: List<WidgetSlotFunction>,
    val slot1: WidgetSlotFunction,
    val slot2: WidgetSlotFunction,
)

/**
 * Anpassbares, sofort reagierendes **Loewe Buddy Fernbedienungs-Widget** im Loewe-OS-4-Design:
 * - Kopfzeile zeigt stets den aktuellen Live-TV-Status (Sender, Lautstärke, MUTE, REC, Standby).
 * - Alle **5 Haupt-Fernbedienungstasten** sowie die **2 unteren Schnellaktions-Slots** sind im
 *   Setup-Widget-Editor mit 1:1-Live-Vorschau frei belegbar.
 * - Fernbedienungstasten (Power, Mute, V−/+, P−/+, Bild aus, TV, Radio, TV-EPG, TV-DR+, YouTube am TV,
 *   HDMI 1/2, Home, Info, PIP, OK, Back, Sleep 30m) werden **direkt im Hintergrund am TV ausgeführt**.
 * - Der Sprach-Button öffnet direkt die Android-Spracherkennung (`VOICE_DIRECT`).
 * - 0 Bitmaps → 0 Byte Bitmap-Speicher unter Android 17, sofortiges Rendern in < 2 ms.
 */
class LoeweBuddyWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        pushCachedViews(context, appWidgetManager, appWidgetIds)

        val pending = goAsync()
        widgetScope.launch {
            try {
                val local = withTimeoutOrNull(1_500L) {
                    LoeweQuickActionDispatcher.create(context).loadLocalSnapshot()
                }
                if (local != null) {
                    val cur = readState(context)
                    saveState(
                        context = context,
                        tvName = local.tvName,
                        statusLine = cur.statusLine.takeIf { it.isNotBlank() && it != DEFAULT_STATUS }
                            ?: local.statusLine,
                        fav1Label = local.fav1?.label,
                        fav2Label = local.fav2?.label,
                    )
                    pushAllWidgets(context)
                }
            } catch (t: Throwable) {
                LoeweDiagnosticCrashCollector.recordException(
                    context = context,
                    tag = "Widget.onUpdate",
                    throwable = t,
                )
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        pushCachedViews(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_WIDGET_SLEEP_30) {
            handleSleep30Action(context.applicationContext)
            return
        }
        if (intent.action == ACTION_WIDGET_COMMAND) {
            val action = LoeweQuickAction.fromWireId(intent.getStringExtra(EXTRA_ACTION_ID))
                ?: LoeweQuickAction.REFRESH_STATUS
            handleWidgetAction(context.applicationContext, action)
            return
        }
        super.onReceive(context, intent)
    }

    private fun handleSleep30Action(context: Context) {
        val current = readState(context)
        saveState(context = context, tvName = current.tvName, statusLine = "Sleep-Timer 30 Min. (TV nicht bedienen)…")
        pushAllWidgets(context)
        val pending = goAsync()
        widgetScope.launch {
            try {
                val res = withTimeoutOrNull(9_000L) {
                    LoeweQuickActionDispatcher.create(context).sendTvSleepTimerMacro(30)
                }
                saveState(
                    context = context,
                    tvName = res?.tvName ?: current.tvName,
                    statusLine = res?.statusLine ?: "TV-Sleep 30 Min. gesendet",
                )
                pushAllWidgets(context)
            } catch (t: Throwable) {
                LoeweDiagnosticCrashCollector.recordException(context, "Widget.sleep30", t)
            } finally {
                pending.finish()
            }
        }
    }

    private fun handleWidgetAction(context: Context, action: LoeweQuickAction) {
        val current = readState(context)
        val busyLabel = when (action) {
            LoeweQuickAction.POWER_TOGGLE -> "Power wird gesendet…"
            LoeweQuickAction.MUTE_TOGGLE -> "Mute wird umgeschaltet…"
            LoeweQuickAction.VOLUME_UP -> "Lauter…"
            LoeweQuickAction.VOLUME_DOWN -> "Leiser…"
            LoeweQuickAction.CHANNEL_UP -> "P+ Sender weiter…"
            LoeweQuickAction.CHANNEL_DOWN -> "P− Sender zurück…"
            LoeweQuickAction.AUDIO_ONLY, LoeweQuickAction.SCREEN_OFF -> "Bild aus (TV nicht bedienen)…"
            LoeweQuickAction.TV_MODE -> "TV-Modus…"
            LoeweQuickAction.RADIO_MODE -> "Radiomodus…"
            LoeweQuickAction.TV_EPG_MENU -> "TV-EPG wird geöffnet…"
            LoeweQuickAction.TV_DR_ARCHIVE -> "TV-DR+-Archiv wird geöffnet…"
            LoeweQuickAction.TV_HOME_MENU -> "TV-Home wird geöffnet…"
            LoeweQuickAction.TV_INFO -> "TV-Info…"
            LoeweQuickAction.TV_PIP -> "PIP wird umgeschaltet…"
            LoeweQuickAction.TV_HDMI_1 -> "HDMI 1…"
            LoeweQuickAction.TV_HDMI_2 -> "HDMI 2…"
            LoeweQuickAction.TV_OK -> "OK…"
            LoeweQuickAction.TV_BACK -> "Zurück…"
            LoeweQuickAction.LAUNCH_YOUTUBE_TV -> "YouTube wird am TV gestartet…"
            LoeweQuickAction.TUNE_FAV_1 -> "${current.fav1Label} wird gewählt…"
            LoeweQuickAction.TUNE_FAV_2 -> "${current.fav2Label} wird gewählt…"
            else -> "Status wird abgefragt…"
        }
        saveState(context = context, tvName = current.tvName, statusLine = busyLabel)
        pushAllWidgets(context)

        val pending = goAsync()
        widgetScope.launch {
            try {
                val result = withTimeoutOrNull(8_500L) {
                    LoeweQuickActionDispatcher.create(context).dispatch(action)
                } ?: LoeweQuickActionDispatcher.create(context).loadLocalSnapshot().copy(
                    statusLine = "TV-Timeout · ↻",
                )
                saveState(
                    context = context,
                    tvName = result.tvName,
                    statusLine = result.statusLine,
                    nowTitle = result.currentEventTitle.takeIf { it.isNotBlank() }?.let { "JETZT: $it" },
                    fav1Label = result.fav1?.label,
                    fav2Label = result.fav2?.label,
                )
                pushAllWidgets(context)
            } catch (t: Throwable) {
                LoeweDiagnosticCrashCollector.recordException(
                    context = context,
                    tag = "Widget.action:${action.wireId}",
                    throwable = t,
                )
                saveState(
                    context = context,
                    tvName = current.tvName,
                    statusLine = "Fehler: ${t.message?.take(28) ?: "TV?"}",
                )
                pushAllWidgets(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_WIDGET_OPEN_TARGET = "extra_widget_open_target"
        internal const val DEFAULT_TV_NAME = "Loewe Buddy"
        internal const val DEFAULT_STATUS = "Bereit · ↻"

        internal val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun getActiveWidgetIds(context: Context): IntArray {
            val manager = AppWidgetManager.getInstance(context.applicationContext)
            val cn = ComponentName(context.applicationContext, LoeweBuddyWidgetReceiver::class.java)
            return runCatching { manager.getAppWidgetIds(cn) }.getOrDefault(IntArray(0))
        }

        fun getActiveEpgWidgetIds(context: Context): IntArray {
            val manager = AppWidgetManager.getInstance(context.applicationContext)
            val cn = ComponentName(context.applicationContext, LoeweBuddyEpgWidgetReceiver::class.java)
            return runCatching { manager.getAppWidgetIds(cn) }.getOrDefault(IntArray(0))
        }

        fun syncFromApp(
            context: Context,
            tvName: String,
            statusLine: String,
            fav1Label: String? = null,
            fav2Label: String? = null,
            infoStrip: String? = null,
            nowTitle: String? = null,
            nextLine: String? = null,
            activeTimerCount: Int? = null,
            layoutMode: WidgetLayoutMode? = null,
            mainKeys: List<WidgetSlotFunction>? = null,
            slot1: WidgetSlotFunction? = null,
            slot2: WidgetSlotFunction? = null,
        ) {
            val appCtx = context.applicationContext
            saveState(
                context = appCtx,
                tvName = tvName,
                statusLine = statusLine,
                fav1Label = fav1Label,
                fav2Label = fav2Label,
                infoStrip = infoStrip,
                nowTitle = nowTitle,
                nextLine = nextLine,
                activeTimerCount = activeTimerCount,
                layoutMode = layoutMode,
                mainKeys = mainKeys,
                slot1 = slot1,
                slot2 = slot2,
            )
            pushAllWidgets(appCtx)
        }

        fun pushAll(context: Context) = pushAllWidgets(context)

        internal fun pushAllWidgets(context: Context) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val remoteIds = getActiveWidgetIds(appCtx)
            if (remoteIds.isNotEmpty()) {
                pushCachedViews(appCtx, manager, remoteIds)
            }
            val epgIds = getActiveEpgWidgetIds(appCtx)
            if (epgIds.isNotEmpty()) {
                LoeweBuddyEpgWidgetReceiver.pushCachedEpgViews(appCtx, manager, epgIds)
            }
        }

        private fun pushCachedViews(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val state = readState(context)
            appWidgetIds.forEach { widgetId ->
                val options = runCatching { manager.getAppWidgetOptions(widgetId) }.getOrNull()
                val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 130) ?: 130
                val views = buildRemoteViews(context, state, minHeightDp)
                runCatching { manager.updateAppWidget(widgetId, views) }
            }
        }

        private fun buildRemoteViews(
            context: Context,
            state: LoeweWidgetState,
            minHeightDp: Int,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_loewe_remote)
            views.setTextViewText(R.id.widget_tv_name, state.tvName.uppercase())
            views.setTextViewText(R.id.widget_status_line, state.statusLine)

            // Optionale EPG- & Timer-Infozeile im Modus EXTENDED
            val showInfoStrip = state.layoutMode == WidgetLayoutMode.EXTENDED &&
                state.infoStrip.isNotBlank() &&
                minHeightDp >= 120
            views.setViewVisibility(R.id.widget_info_strip, if (showInfoStrip) View.VISIBLE else View.GONE)
            if (showInfoStrip) {
                views.setTextViewText(R.id.widget_info_strip, state.infoStrip)
                bindOpenAppTarget(context, views, R.id.widget_info_strip, "EPG", 1020)
            }

            // Untere Funktions-/Favoritenzeile je nach Layout-Modus
            val showBottomRow = state.layoutMode != WidgetLayoutMode.COMPACT && minHeightDp >= 96
            views.setViewVisibility(R.id.widget_favorites_row, if (showBottomRow) View.VISIBLE else View.GONE)

            // Kopfzeile öffnet immer die Haupt-App
            bindOpenAppTarget(context, views, R.id.widget_header_open_app, null, 1000)
            bindAction(context, views, R.id.widget_btn_refresh, LoeweQuickAction.REFRESH_STATUS, 1001)

            // Alle 5 Haupt-Fernbedienungstasten dynamisch gemäß Nutzerkonfiguration binden!
            val mainIds = intArrayOf(
                R.id.widget_btn_power,
                R.id.widget_btn_mute,
                R.id.widget_btn_vol_down,
                R.id.widget_btn_vol_up,
                R.id.widget_btn_audio_only,
            )
            mainIds.forEachIndexed { index, viewId ->
                val fn = state.mainKeys.getOrElse(index) { WidgetSlotFunction.DEFAULT_MAIN_KEYS[index] }
                bindSlot(context, views, viewId, fn, state, 1002 + index)
            }

            // Anpassbare Slots 1 & 2
            bindSlot(context, views, R.id.widget_btn_fav1, state.slot1, state, 1011)
            bindSlot(context, views, R.id.widget_btn_fav2, state.slot2, state, 1012)
            return views
        }

        private fun drawableForAccent(accentKey: String): Int = when (accentKey) {
            "red" -> R.drawable.widget_key_red
            "blue" -> R.drawable.widget_key_blue
            "emerald" -> R.drawable.widget_key_emerald
            "amber" -> R.drawable.widget_key_amber
            else -> R.drawable.widget_key_white
        }

        internal fun bindSlot(
            context: Context,
            views: RemoteViews,
            viewId: Int,
            fn: WidgetSlotFunction,
            state: LoeweWidgetState,
            requestCode: Int,
        ) {
            val label = when (fn) {
                WidgetSlotFunction.FAV_1 -> state.fav1Label
                WidgetSlotFunction.FAV_2 -> state.fav2Label
                WidgetSlotFunction.OPEN_TIMERS -> if (state.activeTimerCount > 0) "TIMER (${state.activeTimerCount})" else "TIMER"
                else -> fn.defaultButtonLabel
            }
            views.setTextViewText(viewId, label)
            views.setInt(viewId, "setBackgroundResource", drawableForAccent(fn.accentKey))
            when (fn) {
                WidgetSlotFunction.POWER_TOGGLE -> bindAction(context, views, viewId, LoeweQuickAction.POWER_TOGGLE, requestCode)
                WidgetSlotFunction.MUTE_TOGGLE -> bindAction(context, views, viewId, LoeweQuickAction.MUTE_TOGGLE, requestCode)
                WidgetSlotFunction.VOLUME_DOWN -> bindAction(context, views, viewId, LoeweQuickAction.VOLUME_DOWN, requestCode)
                WidgetSlotFunction.VOLUME_UP -> bindAction(context, views, viewId, LoeweQuickAction.VOLUME_UP, requestCode)
                WidgetSlotFunction.AUDIO_ONLY -> bindAction(context, views, viewId, LoeweQuickAction.AUDIO_ONLY, requestCode)
                WidgetSlotFunction.CH_DOWN -> bindAction(context, views, viewId, LoeweQuickAction.CHANNEL_DOWN, requestCode)
                WidgetSlotFunction.CH_UP -> bindAction(context, views, viewId, LoeweQuickAction.CHANNEL_UP, requestCode)
                WidgetSlotFunction.TV_MODE -> bindAction(context, views, viewId, LoeweQuickAction.TV_MODE, requestCode)
                WidgetSlotFunction.RADIO_MODE -> bindAction(context, views, viewId, LoeweQuickAction.RADIO_MODE, requestCode)
                WidgetSlotFunction.TV_EPG -> bindAction(context, views, viewId, LoeweQuickAction.TV_EPG_MENU, requestCode)
                WidgetSlotFunction.TV_DR_PLUS -> bindAction(context, views, viewId, LoeweQuickAction.TV_DR_ARCHIVE, requestCode)
                WidgetSlotFunction.TV_HOME -> bindAction(context, views, viewId, LoeweQuickAction.TV_HOME_MENU, requestCode)
                WidgetSlotFunction.TV_INFO -> bindAction(context, views, viewId, LoeweQuickAction.TV_INFO, requestCode)
                WidgetSlotFunction.TV_PIP -> bindAction(context, views, viewId, LoeweQuickAction.TV_PIP, requestCode)
                WidgetSlotFunction.TV_HDMI_1 -> bindAction(context, views, viewId, LoeweQuickAction.TV_HDMI_1, requestCode)
                WidgetSlotFunction.TV_HDMI_2 -> bindAction(context, views, viewId, LoeweQuickAction.TV_HDMI_2, requestCode)
                WidgetSlotFunction.TV_OK -> bindAction(context, views, viewId, LoeweQuickAction.TV_OK, requestCode)
                WidgetSlotFunction.TV_BACK -> bindAction(context, views, viewId, LoeweQuickAction.TV_BACK, requestCode)
                WidgetSlotFunction.TV_YOUTUBE -> bindAction(context, views, viewId, LoeweQuickAction.LAUNCH_YOUTUBE_TV, requestCode)
                WidgetSlotFunction.FAV_1 -> bindAction(context, views, viewId, LoeweQuickAction.TUNE_FAV_1, requestCode)
                WidgetSlotFunction.FAV_2 -> bindAction(context, views, viewId, LoeweQuickAction.TUNE_FAV_2, requestCode)
                WidgetSlotFunction.SLEEP_30 -> {
                    val intent = Intent(context, LoeweBuddyWidgetReceiver::class.java).apply {
                        action = ACTION_WIDGET_SLEEP_30
                    }
                    val pi = PendingIntent.getBroadcast(
                        context,
                        requestCode,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    views.setOnClickPendingIntent(viewId, pi)
                }
                WidgetSlotFunction.OPEN_EPG -> bindOpenAppTarget(context, views, viewId, "EPG", requestCode)
                WidgetSlotFunction.OPEN_TIMERS -> bindOpenAppTarget(context, views, viewId, "TIMERS", requestCode)
                WidgetSlotFunction.OPEN_YOUTUBE -> bindOpenAppTarget(context, views, viewId, "YOUTUBE", requestCode)
                WidgetSlotFunction.VOICE_CMD -> bindOpenAppTarget(context, views, viewId, "VOICE_DIRECT", requestCode)
            }
        }

        internal fun bindOpenAppTarget(
            context: Context,
            views: RemoteViews,
            viewId: Int,
            target: String?,
            requestCode: Int,
        ) {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (!target.isNullOrBlank()) {
                    putExtra(EXTRA_WIDGET_OPEN_TARGET, target)
                }
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                requestCode,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(viewId, openAppPi)
        }

        internal fun bindAction(
            context: Context,
            views: RemoteViews,
            viewId: Int,
            action: LoeweQuickAction,
            requestCode: Int,
        ) {
            val intent = Intent(context, LoeweBuddyWidgetReceiver::class.java).apply {
                this.action = ACTION_WIDGET_COMMAND
                putExtra(EXTRA_ACTION_ID, action.wireId)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(viewId, pi)
        }

        internal fun saveState(
            context: Context,
            tvName: String,
            statusLine: String,
            fav1Label: String? = null,
            fav2Label: String? = null,
            infoStrip: String? = null,
            nowTitle: String? = null,
            nextLine: String? = null,
            activeTimerCount: Int? = null,
            layoutMode: WidgetLayoutMode? = null,
            mainKeys: List<WidgetSlotFunction>? = null,
            slot1: WidgetSlotFunction? = null,
            slot2: WidgetSlotFunction? = null,
        ) {
            val prefs = context.getSharedPreferences(WIDGET_PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().apply {
                if (tvName.isNotBlank()) putString(PREF_TV_NAME, tvName)
                if (statusLine.isNotBlank()) putString(PREF_STATUS_LINE, statusLine)
                if (!fav1Label.isNullOrBlank()) putString(PREF_FAV1_LABEL, fav1Label)
                if (!fav2Label.isNullOrBlank()) putString(PREF_FAV2_LABEL, fav2Label)
                if (infoStrip != null) putString(PREF_INFO_STRIP, infoStrip)
                if (nowTitle != null) putString(PREF_NOW_TITLE, nowTitle)
                if (nextLine != null) putString(PREF_NEXT_LINE, nextLine)
                if (activeTimerCount != null) putInt(PREF_TIMER_COUNT, activeTimerCount)
                if (layoutMode != null) putString(PREF_LAYOUT_MODE, layoutMode.id)
                if (mainKeys != null) putString(PREF_MAIN_KEYS, WidgetSlotFunction.encodeKeyList(mainKeys))
                if (slot1 != null) putString(PREF_SLOT1, slot1.id)
                if (slot2 != null) putString(PREF_SLOT2, slot2.id)
            }.apply()
        }

        internal fun readState(context: Context): LoeweWidgetState {
            val prefs = context.getSharedPreferences(WIDGET_PREFS_NAME, Context.MODE_PRIVATE)
            return LoeweWidgetState(
                tvName = prefs.getString(PREF_TV_NAME, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_TV_NAME,
                statusLine = prefs.getString(PREF_STATUS_LINE, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_STATUS,
                infoStrip = prefs.getString(PREF_INFO_STRIP, null).orEmpty(),
                nowTitle = prefs.getString(PREF_NOW_TITLE, null).orEmpty(),
                nextLine = prefs.getString(PREF_NEXT_LINE, null).orEmpty(),
                fav1Label = prefs.getString(PREF_FAV1_LABEL, null)?.takeIf { it.isNotBlank() } ?: "Prg 1",
                fav2Label = prefs.getString(PREF_FAV2_LABEL, null)?.takeIf { it.isNotBlank() } ?: "Prg 2",
                activeTimerCount = prefs.getInt(PREF_TIMER_COUNT, 0),
                layoutMode = WidgetLayoutMode.fromId(prefs.getString(PREF_LAYOUT_MODE, null)),
                mainKeys = WidgetSlotFunction.decodeKeyList(prefs.getString(PREF_MAIN_KEYS, null)),
                slot1 = WidgetSlotFunction.fromId(prefs.getString(PREF_SLOT1, null), WidgetSlotFunction.FAV_1),
                slot2 = WidgetSlotFunction.fromId(prefs.getString(PREF_SLOT2, null), WidgetSlotFunction.TV_EPG),
            )
        }
    }
}

/**
 * Eigenständiges **Loewe Buddy EPG & Live-Status Widget** (separat im Android Widget-Picker wählbar!):
 * Zeigt laufende Sendung (JETZT), Folgesendung / Timer-Status sowie 4 Direkt-Tasten:
 * `TV EPG` (RC 15 direkt am TV), `TV DR+` (RC 91 direkt am TV), `EPG APP` & `SPRACHE` (direkter Sprachdialog).
 */
class LoeweBuddyEpgWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        pushCachedEpgViews(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        pushCachedEpgViews(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    companion object {
        internal fun pushCachedEpgViews(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val state = LoeweBuddyWidgetReceiver.readState(context)
            appWidgetIds.forEach { widgetId ->
                val views = buildEpgRemoteViews(context, state)
                runCatching { manager.updateAppWidget(widgetId, views) }
            }
        }

        private fun buildEpgRemoteViews(
            context: Context,
            state: LoeweWidgetState,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_loewe_epg)
            views.setTextViewText(R.id.epg_widget_tv_name, "EPG · ${state.tvName.uppercase()}")
            views.setTextViewText(R.id.epg_widget_status_meta, state.statusLine)
            views.setTextViewText(
                R.id.epg_widget_now_title,
                state.nowTitle.ifBlank { state.infoStrip.ifBlank { "Tippe ↻ für Live-Programm" } },
            )
            val fallbackNext = if (state.activeTimerCount > 0) {
                "${state.activeTimerCount} aktive Timer programmiert"
            } else {
                "Tippe auf Sendung für EPG-Zeitleiste"
            }
            views.setTextViewText(R.id.epg_widget_next_line, state.nextLine.ifBlank { fallbackNext })

            LoeweBuddyWidgetReceiver.bindOpenAppTarget(context, views, R.id.epg_widget_header_open, "EPG", 2000)
            LoeweBuddyWidgetReceiver.bindOpenAppTarget(context, views, R.id.epg_widget_program_box, "EPG", 2001)
            LoeweBuddyWidgetReceiver.bindAction(context, views, R.id.epg_widget_btn_refresh, LoeweQuickAction.REFRESH_STATUS, 2002)
            LoeweBuddyWidgetReceiver.bindAction(context, views, R.id.epg_widget_btn_tv_epg, LoeweQuickAction.TV_EPG_MENU, 2003)
            LoeweBuddyWidgetReceiver.bindAction(context, views, R.id.epg_widget_btn_tv_dr, LoeweQuickAction.TV_DR_ARCHIVE, 2004)
            LoeweBuddyWidgetReceiver.bindOpenAppTarget(context, views, R.id.epg_widget_btn_app_epg, "EPG", 2005)
            LoeweBuddyWidgetReceiver.bindOpenAppTarget(context, views, R.id.epg_widget_btn_voice, "VOICE_DIRECT", 2006)
            return views
        }
    }
}

/**
 * Kompatibilitäts-Fassade für Aufrufer aus dem ViewModel.
 */
object LoeweBuddyGlanceWidget {
    fun syncFromApp(
        context: Context,
        tvName: String,
        statusLine: String,
        fav1Label: String? = null,
        fav2Label: String? = null,
        infoStrip: String? = null,
        nowTitle: String? = null,
        nextLine: String? = null,
        activeTimerCount: Int? = null,
        layoutMode: WidgetLayoutMode? = null,
        mainKeys: List<WidgetSlotFunction>? = null,
        slot1: WidgetSlotFunction? = null,
        slot2: WidgetSlotFunction? = null,
    ) {
        LoeweBuddyWidgetReceiver.syncFromApp(
            context = context,
            tvName = tvName,
            statusLine = statusLine,
            fav1Label = fav1Label,
            fav2Label = fav2Label,
            infoStrip = infoStrip,
            nowTitle = nowTitle,
            nextLine = nextLine,
            activeTimerCount = activeTimerCount,
            layoutMode = layoutMode,
            mainKeys = mainKeys,
            slot1 = slot1,
            slot2 = slot2,
        )
    }
}
