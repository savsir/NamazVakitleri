-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keep,includedescriptorclasses class com.savsir.namazvakitleri.data.**$$serializer { *; }
-keepclassmembers class com.savsir.namazvakitleri.data.** {
    *** Companion;
}

# Glance arka planda WorkManager kullanır; WorkManager Room veritabanını yansımayla
# (WorkDatabase_Impl, argümansız kurucu) oluşturur. R8 bunu silerse release açılışta çöker.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
