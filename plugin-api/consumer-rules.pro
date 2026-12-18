# Keep LauncherPlugin implementations and their no-arg entrypoints under R8 optimization.
-keep class * implements com.jwwhangbo.tossfront_custom_launcher.plugin.api.LauncherPlugin {
    public <init>();
}

# Preserve kotlinx.serialization generated serializers for plugin data models.
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.jwwhangbo.tossfront_custom_launcher.plugins.**$$serializer { *; }
-keepclassmembers class com.jwwhangbo.tossfront_custom_launcher.plugins.** {
    *** Companion;
}
-keepclasseswithmembers class com.jwwhangbo.tossfront_custom_launcher.plugins.** {
    kotlinx.serialization.KSerializer serializer(...);
}
