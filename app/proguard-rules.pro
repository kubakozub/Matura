# Reguly R8 dla wydania (isMinifyEnabled = true w app/build.gradle.kts, od 0.9.19).
# R8 usuwa kod, do ktorego siega sie przez refleksje — kazda nowa biblioteka z refleksja
# (albo JNI) potrzebuje tu wpisu, a brak wychodzi dopiero w dzialaniu, nie przy budowaniu.

# kotlinx.serialization dobiera serializatory po nazwie klasy
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Rozpoznawanie offline (TYLKO build z -Pvosk=true): Vosk wola JNA, a JNA siega do klas
# i pol przez refleksje z kodu natywnego. W zwyklym wydaniu tych klas nie ma i reguly nic nie robia.
-keep class com.sun.jna.** { *; }
-keep class * extends com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.**
-dontwarn java.beans.**

# Czytelne komunikaty wyjatkow zapisu i slady stosu z raportow Play Console (mapping.txt w .aab).
-keepnames class com.matura.app.data.ZapisException
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
