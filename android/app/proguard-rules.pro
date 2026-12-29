# Keep kotlinx.serialization serializers & Danbooru models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.danbooru.grabber.data.**$$serializer { *; }
-keepclassmembers class com.danbooru.grabber.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.danbooru.grabber.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn okhttp3.**
-dontwarn okio.**
