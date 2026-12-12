-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,InnerClasses,Signature

-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <init>(...);
}
-keep,includedescriptorclasses class com.sai.admin.**$$serializer { *; }
-keepclassmembers class com.sai.admin.** {
    *** Companion;
}
-keepclasseswithmembers class com.sai.admin.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.sai.admin.** { *; }
-keepclassmembers @kotlinx.serialization.Serializable class com.sai.admin.** { *; }
-keep class kotlinx.serialization.** { *; }
-dontwarn kotlinx.serialization.**

-dontwarn kotlinx.atomicfu.**
-dontwarn io.ktor.**
-keep class io.ktor.** { *; }
-dontwarn org.slf4j.**
-dontwarn java.lang.instrument.**
-dontwarn java.lang.management.**

-keep class io.github.jan.supabase.** { *; }
-dontwarn io.github.jan.supabase.**

-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}
