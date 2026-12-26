-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers enum * { *; }

# Keep JNI bridge and native DTOs intact
-keep class ru.stormgames.snes.NativeCore {
    public static *;
    private static *;
}
-keep class ru.stormgames.snes.RomInfo { *; }
-keep class ru.stormgames.snes.NativeCore$NetplayStatusInfo { *; }
-keep class ru.stormgames.snes.NativeCore$NetplayLanRoomInfo { *; }

# Keep kotlinx.serialization DTOs and generated serializers
-keepattributes RuntimeVisibleAnnotations,InnerClasses
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class com.stormsnes.emulator.**$$serializer { *; }
-keepclassmembers class com.stormsnes.emulator.** {
    *** Companion;
}
-keepclasseswithmembers class com.stormsnes.emulator.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Manifest-referenced components
-keep class com.stormsnes.emulator.StormSnesApplication { *; }
-keep class com.stormsnes.emulator.update.UpdateContentProvider { *; }

# Keep Parcelables & standard JSON/Coil integrations
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keep class org.json.** { *; }
-keep class coil.** { *; }
-keep class * implements coil.fetch.Fetcher { *; }
-keep class * implements coil.fetch.Fetcher$Factory { *; }

# Suppress optional SLF4J static binder lookup from junrar
-dontwarn org.slf4j.impl.StaticLoggerBinder
-keep class com.stormsnes.emulator.vulkandriver.** { *; }
