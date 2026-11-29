# Pantry release rules. Most libraries ship consumer rules (ML Kit, Play services, Firebase
# components, CameraX, SQLDelight, kotlinx-serialization, Coil, OkHttp, Compose); these cover the
# gaps and keep crash reports readable.

# Readable stack traces (line numbers; the mapping file turns names back).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- Ktor ---
# HttpClient { } with no engine finds OkHttp through ServiceLoader (META-INF/services).
-keep class * implements io.ktor.client.HttpClientEngineContainer { <init>(); }
-keep class io.ktor.client.engine.okhttp.OkHttpEngineContainer { *; }
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**

# --- kotlinx-serialization (backup data.json) ---
# The library's rules keep generated serializers; also keep our @Serializable backup rows whole
# so the field names in data.json never change.
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class app.mypantry.fridge.data.backup.**$$serializer { *; }
-keepclassmembers class app.mypantry.fridge.data.backup.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class app.mypantry.fridge.** { *; }

# --- Our enums ---
# Looked up by name (ExportFirst.valueOf, saved screen state): keep the constant names as written.
-keepclassmembers enum app.mypantry.fridge.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}

# --- Open Food Facts parsing ---
# Parsed with JsonElement (no reflection); nothing extra needed.

# --- ML Kit ---
# Barcode and text recognition load native code (libbarhopper_v3, libmlkit_google_ocr_pipeline)
# whose JNI callbacks look up Java classes by name; ML Kit's own rules cover them. Belt and braces:
-keep class com.google.mlkit.vision.barcode.internal.** { *; }
-keep class com.google.mlkit.vision.text.internal.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode_bundled.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_bundled_common.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
