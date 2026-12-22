# Keep LiteRT and ML Kit classes intact
-keep class com.google.ai.edge.litert.** { *; }
-keep class com.google.mlkit.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    public <init>();
}
