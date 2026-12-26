# MB Account — R8 full mode rules.
# Keep this file minimal: shrinking/obfuscation/optimization stay aggressive.

# AndroidX WebKit profile APIs are called through the library, no reflection here.
-dontwarn androidx.webkit.**

# DataStore / coroutines metadata is not needed at runtime.
-dontwarn kotlinx.coroutines.**
-dontwarn org.jetbrains.annotations.**

# Compose runtime keeps its own rules via consumer ProGuard files.

# Strip verbose logging from release builds.
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
}
