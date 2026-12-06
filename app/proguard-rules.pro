# Keep source file and line numbers for Play Console stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep JNI native bridge methods
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.timbre.dsp.DSPEngine { *; }

# Keep Gson @SerializedName models & fields
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.timbre.dsp.data.api.** { *; }
-keep class com.timbre.dsp.model.** { *; }

# Keep Kotlinx Serialization NavKeys
-keepclassmembers class com.timbre.dsp.Main** { *; }

# Keep Shizuku IPC binder classes
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
