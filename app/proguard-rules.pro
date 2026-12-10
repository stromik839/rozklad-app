# kotlinx.serialization: класи даних зберігаються як є (назви полів = ключі JSON)
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class rozklad.app.o.**$$serializer { *; }
-keepclassmembers class rozklad.app.o.** { *** Companion; kotlinx.serialization.KSerializer serializer(...); }
-keepclasseswithmembers class rozklad.app.o.** { kotlinx.serialization.KSerializer serializer(...); }
# сканер QR
-keep class com.journeyapps.barcodescanner.** { *; }
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
