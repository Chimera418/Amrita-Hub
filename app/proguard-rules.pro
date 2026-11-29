-keep class edu.amrita.feedbackautomater.** { *; }
-dontwarn org.jsoup.**
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-keep class org.jsoup.nodes.** { *; }
-keep class edu.amrita.allinone.engine.PortalBrowserActivity$PortalJsBridge { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
