# The JNI bridge is resolved by symbol name: never rename or strip it.
-keep class com.ferris.browser.core.RrfCore { *; }
-keepclasseswithmembernames class * { native <methods>; }
# WebView JS interfaces, if any are added later
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
