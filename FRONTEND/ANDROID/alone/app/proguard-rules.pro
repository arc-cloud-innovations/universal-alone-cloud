# Proguard rules for ALONE Assistant
-keepattributes *Annotation*
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.alone.brain.** { *; }
-keep class com.alone.actions.** { *; }
-keep class com.alone.auth.** { *; }
