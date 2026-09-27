# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class id.famos.app.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
