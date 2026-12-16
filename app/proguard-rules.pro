-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.yellowdking.threedkg.**$$serializer { *; }
-keepclassmembers class com.yellowdking.threedkg.** {
    *** Companion;
}
-keepclasseswithmembers class com.yellowdking.threedkg.** {
    kotlinx.serialization.KSerializer serializer(...);
}
