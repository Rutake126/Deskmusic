# Prismal AGSL Liquid Glass
-keep class com.styropyr0.prismal.** { *; }
-dontwarn com.styropyr0.prismal.**

# AndroidX Startup
-keep class * implements androidx.startup.Initializer { *; }
-keep class androidx.startup.** { *; }

# Keep Hilt-generated classes
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.HiltAndroidApp { *; }

# Keep Room Database & DAOs
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class com.deckmusic.app.data.local.** { *; }
-keep class * implements androidx.room.EntityDeletionOrUpdateAdapter { *; }
-keep class * implements androidx.room.EntityInsertionAdapter { *; }
-dontwarn androidx.room.paging.**

# Keep Media3 session callbacks
-keep class androidx.media3.session.** { *; }
-keep class androidx.media3.exoplayer.** { *; }
-dontwarn androidx.media3.**

# Keep DataStore
-keep class androidx.datastore.** { *; }

# Keep Coil
-keep class coil.** { *; }

# Keep Palette
-keep class androidx.palette.** { *; }

# Keep Online Provider models & implementations
-keep class com.deckmusic.app.data.source.provider.** { *; }

# Keep Models & Settings
-keep class com.deckmusic.app.data.model.** { *; }
-keep class com.deckmusic.app.playback.model.** { *; }
-keep class com.deckmusic.app.ui.theme.** { *; }

# Keep Material3
-dontwarn androidx.compose.material3.**

-keepattributes *Annotation*,InnerClasses,EnclosingMethod,Signature
