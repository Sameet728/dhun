# Dhun release rules

# Model classes are serialized field by field; keeping them also keeps the
# stable Song shape used by favorites, albums and the restored queue.
-keep class com.sangeet.music.model.** { *; }

# Preferences store these enum names as strings, so obfuscation must not
# rename the constants.
-keepclassmembers enum com.sangeet.music.data.AudioQuality { *; }
-keepclassmembers enum com.sangeet.music.lyrics.LyricsSource { *; }
-keepclassmembers enum com.sangeet.music.ui.theme.AppThemeMode { *; }

# OkHttp optionally references platform TLS providers that are not shipped.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
