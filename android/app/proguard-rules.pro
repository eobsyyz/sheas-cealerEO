# Keep gomobile bindings
-keep class go.** { *; }
-keep class cealercore.** { *; }

# Keep Compose metadata
-keepclassmembers class androidx.compose.runtime.Recomposer { *; }

# Keep kotlinx.serialization
-keepattributes *Annotation*, InnerClasses, Signature
-keepclassmembers class ** {
    @kotlinx.serialization.Serializable *;
}
-keepclassmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class * {
    public static kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.eobsyyz.sheascealereo.**$$serializer { *; }
-keepclassmembers class com.eobsyyz.sheascealereo.** {
    *** Companion;
}

# Ignore common warnings
-dontwarn androidx.compose.**
-dontwarn kotlinx.serialization.**
-dontwarn go.**
