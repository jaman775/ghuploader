# Nothing needs reflection: JSON is parsed with org.json, no serialization libraries.
-dontwarn kotlinx.coroutines.debug.**
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
