# OkHttp, Media3, Compose and jsoup ship their own rules.
-dontwarn com.google.re2j.**
# Sherpa-ONNX is called from and into native code by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }
