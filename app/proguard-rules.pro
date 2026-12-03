# The automation script calls these methods by name through addJavascriptInterface.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

# Stored JSON models (kotlinx.serialization ships its own rules; keep field names stable anyway).
-keep @kotlinx.serialization.Serializable class dev.pambudi.streaktok.data.** { *; }
