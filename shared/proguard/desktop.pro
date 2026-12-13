# ProGuard rules for the macOS and Windows release builds (desktop/mac, desktop/windows).
# Compose Desktop adds its own rules for Compose and Kotlin; these keep what is reached by
# reflection and JNI. Shrinking removes unused library code while names stay readable (no obfuscation).

-dontobfuscate

# KS ZipExtractor, ks-utility, and ks-utility:archive-engine (including UnrarNative JNI classes and callbacks).
-keep class com.ks.** { *; }

# JNA: its own classes, and every interface, structure and callback it maps to native code.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.Library { *; }
-keep class * implements com.sun.jna.Callback { *; }
-keep class * extends com.sun.jna.Structure { *; }
-dontwarn com.sun.jna.**

# Coroutines' Swing dispatcher is found through ServiceLoader.
-keep class kotlinx.coroutines.swing.** { *; }
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler { *; }
-dontwarn kotlinx.coroutines.**

# Skia (Compose's renderer) is reached from native code.
-keep class org.jetbrains.skia.** { *; }
-keep class org.jetbrains.skiko.** { *; }

# Apache Commons Compress and Tukaani XZ (used by archive-engine for 7z, tar*, gz, bz2, xz, and ZIP codecs).
# Avoid keeping `harmony.pack200` (which references optional `org.objectweb.asm.Attribute` not used by KS ZipExtractor).
-keep class org.apache.commons.compress.archivers.** { *; }
-keep class org.apache.commons.compress.compressors.** { *; }
-keep class org.apache.commons.compress.utils.** { *; }
-keep class org.apache.commons.compress.CompressException { *; }
-keep class org.apache.commons.compress.MemoryLimitException { *; }
-keep class org.apache.commons.compress.PasswordRequiredException { *; }
-keep class org.tukaani.xz.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.commons.codec.**
-dontwarn org.apache.commons.io.**
-dontwarn org.apache.commons.lang3.**
-dontwarn org.objectweb.asm.**
-dontwarn org.brotli.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.osgi.**
-dontwarn com.apple.eawt.**
