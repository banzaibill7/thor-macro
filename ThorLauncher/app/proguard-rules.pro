# Keep JavaScriptInterface methods for OverlayService GameFAQs bridge
-keepattributes *Annotation*
-keepclassmembers class com.thormacro.launcher.** {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep Shizuku & HiddenApiBypass reflection / AIDL interfaces
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-keep class org.lsposed.hiddenapibypass.** { *; }

# Keep ML Kit native JNI hooks & model classes
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-keep class com.google.android.libraries.vision.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
-dontwarn com.google.android.libraries.**
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**
-dontwarn org.lsposed.hiddenapibypass.**
-dontwarn java.lang.invoke.**
