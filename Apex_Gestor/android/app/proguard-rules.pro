# Keep stack trace line numbers for crash reporting while obfuscating symbols
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Capacitor core bridge and plugins
-keep class com.getcapacitor.** { *; }
-keep @com.getcapacitor.annotation.CapacitorPlugin class * { *; }
-keepclassmembers class * extends com.getcapacitor.Plugin {
    @com.getcapacitor.PluginMethod <methods>;
}
-keep class br.com.apexgestor.app.** { *; }

# WebView JavaScript bridge interfaces
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Cordova compatibility layer
-keep class org.apache.cordova.** { *; }
-dontwarn org.apache.cordova.**

# AndroidX Security & Keystore
-keep class androidx.security.** { *; }
-dontwarn androidx.security.**
