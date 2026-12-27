# Regles R8 de Kalan (version release)

# Journaux : aucun en version diffusee
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static boolean isLoggable(java.lang.String, int);
}

# Point d'entree declare dans le manifeste
-keep class com.kalan.app.MainActivity { *; }
