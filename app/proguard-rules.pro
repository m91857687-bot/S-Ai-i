# Keep source file and line numbers for readable crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,InnerClasses,Signature

# Keep kotlinx.serialization serializers & @Serializable models across com.sai.app
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <init>(...);
}
-keep,includedescriptorclasses class com.sai.app.**$$serializer { *; }
-keepclassmembers class com.sai.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.sai.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.sai.app.** { *; }
-keepclassmembers @kotlinx.serialization.Serializable class com.sai.app.** { *; }
-keep class kotlinx.serialization.** { *; }
-dontwarn kotlinx.serialization.**

# Ktor & Kotlin Coroutines
-dontwarn kotlinx.atomicfu.**
-dontwarn io.ktor.**
-keep class io.ktor.** { *; }
-dontwarn org.slf4j.**
-dontwarn java.lang.instrument.**
-dontwarn java.lang.management.**

# Supabase
-keep class io.github.jan.supabase.** { *; }
-dontwarn io.github.jan.supabase.**

# DataStore
-dontwarn androidx.datastore.**

# AndroidX & Compose
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}
