# Keep Hilt-generated classes
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.HiltAndroidApp { *; }

# Keep Media3 session callbacks
-keep class androidx.media3.session.** { *; }

# Keep JavaScript Interface & JsSourceEngine for Release build
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.deckmusic.app.data.source.js.** { *; }

# Keep Online Provider models & implementations
-keep class com.deckmusic.app.data.source.provider.** { *; }

