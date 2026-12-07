# FreshStock POS R8 / ProGuard rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Room Entities, DAOs, and Database
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.room.RoomDatabase$Callback
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keepclassmembers class * {
    @androidx.room.ColumnInfo <fields>;
    @androidx.room.PrimaryKey <fields>;
}

# Hilt / WorkManager Workers
-keepclassmembers class * extends androidx.work.CoroutineWorker {
    public <init>(...);
}
-keepclassmembers class * extends androidx.work.ListenableWorker {
    public <init>(...);
}
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }

# Keep Kotlin coroutines metadata lightly for debuggable stack frames
-dontwarn kotlinx.coroutines.**
-dontwarn java.lang.invoke.StringConcatFactory
