# ==============================================================================
# Reglas ProGuard / R8 para CobreWash Android
# ==============================================================================

# --- Kotlinx Serialization ---
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt

# Conservar serializers y objetos Companion generados
-keepclassmembers class * {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class kotlinx.serialization.** { *; }

# Modelos serializables de CobreWash
-keep @kotlinx.serialization.Serializable class com.elcobre.lavanderiaelcobre.** { *; }
-keep class com.elcobre.lavanderiaelcobre.data.model.** { *; }
-keep class com.elcobre.lavanderiaelcobre.data.auth.** { *; }
-keep class com.elcobre.lavanderiaelcobre.data.offline.** { *; }

# --- WorkManager y Room (R8 Full Mode / AGP 9 exige conservar <init>() explícitamente) ---
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# --- Firebase & DataConnect ---
# Conservar el SDK generado y los conectores para evitar truncamiento de campos en queries
-keep class com.google.firebase.dataconnect.** { *; }
-keep class com.elcobre.lavanderiaelcobre.dataconnect.** { *; }
-keepclassmembers class com.elcobre.lavanderiaelcobre.dataconnect.** { *; }

# Protobuf Lite (Firebase Data Connect accede por reflexión a los campos de GeneratedMessageLite)
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}

# gRPC (providers cargados dinámicamente por ServiceLoader / Class.forName en Data Connect)
-keep class io.grpc.ManagedChannelProvider { *; }
-keep class * extends io.grpc.ManagedChannelProvider { *; }
-keep class io.grpc.NameResolverProvider { *; }
-keep class * extends io.grpc.NameResolverProvider { *; }
-keep class io.grpc.LoadBalancerProvider { *; }
-keep class * extends io.grpc.LoadBalancerProvider { *; }
-keep class io.grpc.okhttp.OkHttpChannelProvider { *; }
-keep class io.grpc.internal.DnsNameResolverProvider { *; }
-keep class io.grpc.internal.PickFirstLoadBalancerProvider { *; }

# --- Jetpack Compose Multiplatform ---
-keep class androidx.compose.** { *; }
-keepclassmembers class * {
    @androidx.compose.runtime.Composable *;
}

# --- Coroutines ---
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# --- ML Kit & CameraX ---
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# --- Dependencias opcionales / solo compilación (Guava/gRPC y helper opcional de Data Connect) ---
-dontwarn com.google.j2objc.annotations.ReflectionSupport
-dontwarn com.google.j2objc.annotations.RetainedWith
-dontwarn kotlinx.datetime.LocalDate
