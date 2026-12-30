# Loewe Buddy — R8 / ProGuard Keep-Regeln (minimal & gezielt)

# WebView @JavascriptInterface-Brücke im Assist-Media-OLED-YouTube-Player
# (onEmbedError für 152-4-Fallback & onTimeUpdate für sekundengenaue TV-Übergabe)
-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Android Foreground-Services (DLNA-Medienserver & REST-API im Hintergrund)
-keep class de.loewe.remote.data.network.LoeweDmsForegroundService { *; }
-keep class de.loewe.remote.data.network.LoeweRestApiForegroundService { *; }

# Natives Android Homescreen-Widget (AppWidgetProvider) & Gemini AppFunctions Service
-keep class de.loewe.remote.widget.LoeweBuddyWidgetReceiver { *; }
-keep class de.loewe.remote.ai.** { *; }

# Saubere Stacktraces für Diagnose & Fehlerberichte
-keepattributes SourceFile,LineNumberTable
