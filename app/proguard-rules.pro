# Add project specific ProGuard rules here.
# Optimized for publication, releasing, and reducing APK size with NewPipeExtractor & Media3.

# NewPipeExtractor & Jsoup
-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.schabi.newpipe.extractor.**
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# OkHttp & Okio
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep class okio.** { *; }

# Media3 Exoplayer & Session
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Room Database
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase

# JSON / DataStore
-keepattributes *Annotation*, Signature
-keep class com.example.model.** { *; }
-keep class com.example.data.local.** { *; }

# Retain line numbers for crash reporting if needed, or remove for max size reduction
-keepattributes SourceFile,LineNumberTable
