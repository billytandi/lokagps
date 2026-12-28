# Keep AIDL and serialization models in release builds if minification is enabled later.
-keep class com.lokagps.app.ipc.** { *; }
-keep @kotlinx.serialization.Serializable class com.lokagps.app.core.model.** { *; }
