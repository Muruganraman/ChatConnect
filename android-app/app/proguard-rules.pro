# Keep DTO models serialized by Gson / Retrofit
-keep class com.chatconnect.app.data.model.** { *; }
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses
-dontwarn okhttp3.**
-dontwarn okio.**
