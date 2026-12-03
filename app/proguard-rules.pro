# Keep model metadata and SQLite reflection-free data classes stable where required.
-keepattributes Signature,*Annotation*
-keep class org.json.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**

# The local inference library loads native components and may use reflected entry points.
-keep class dev.ffmpegkit.llama.** { *; }
-dontwarn dev.ffmpegkit.llama.**
