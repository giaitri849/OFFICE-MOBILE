# Edu Office R8 / ProGuard Keep Rules for 100% Release Compatibility

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Preserve @Keep annotated classes and members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Preserve WebView @JavascriptInterface bridges across Word, Excel, PowerPoint, PDF
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.example.ui.editors.*JsBridge { *; }
-keep class com.example.ui.editors.EdgeGuardedPdfWebView { *; }

# Preserve data models, GitHub Release JSON DTOs, and Office/PDF/Video utilities
-keep class com.example.data.model.** { *; }
-keep class com.example.data.remote.** { *; }
-keep class com.example.data.repository.AppUpdateInfo { *; }
-keep class com.example.data.repository.UpdateCheckResult* { *; }
-keep class com.example.data.util.** { *; }

# Preserve pdfbox-android classes and resources
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn org.bouncycastle.**
-dontwarn javax.xml.**
-dontwarn java.awt.**
