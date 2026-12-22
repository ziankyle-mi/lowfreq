# lowfreq release shrinker rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# kotlinx.serialization
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# NewPipeExtractor + Rhino JS engine
-dontwarn org.mozilla.javascript.**
-dontwarn org.jsoup.**
-dontwarn org.schabi.newpipe.**
-keep class org.schabi.newpipe.** { *; }
-keep class org.mozilla.javascript.** { *; }

# Media3 / OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
