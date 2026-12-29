# PhoneAgent AI ProGuard / R8 Rules

# Keep Kotlinx Serialization models & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.phoneagent.app.**$$serializer { *; }
-keepclassmembers class com.phoneagent.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.phoneagent.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room entities & DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# Keep MediaPipe GenAI JNI hooks
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**

# Keep Android Accessibility & Overlay Services
-keep class com.phoneagent.app.control.AgentAccessibilityService { *; }
-keep class com.phoneagent.app.overlay.OverlayHudService { *; }
