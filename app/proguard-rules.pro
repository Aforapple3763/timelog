# Strip any debug logging in release builds (defense-in-depth).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
