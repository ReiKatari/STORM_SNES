-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers enum * { *; }

# Keep JNI bridge and native DTOs intact
-keep class ru.stormgames.snes.NativeCore { *; }
-keep class ru.stormgames.snes.RomInfo { *; }
-keep class ru.stormgames.snes.** { *; }

# Keep app models, preferences, RetroAchievements, and Dual-Mirror Updater DTOs
-keep class com.stormsnes.emulator.model.** { *; }
-keep class com.stormsnes.emulator.data.** { *; }
-keep class com.stormsnes.emulator.update.** { *; }
-keep class com.stormsnes.emulator.vulkandriver.** { *; }
-keep class com.stormsnes.emulator.sgw.** { *; }

# Keep Parcelables & standard JSON/Coil integrations
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keep class org.json.** { *; }
-keep class coil.** { *; }
-keep class * implements coil.fetch.Fetcher { *; }
-keep class * implements coil.fetch.Fetcher$Factory { *; }
