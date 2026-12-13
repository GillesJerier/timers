# Keep the app's own classes (small) so kotlinx.serialization and the service work after R8.
-keep class com.gorilla.timer.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature
