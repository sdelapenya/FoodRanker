# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Eliminar logs verbose/debug en release (mantenemos error y warning)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Mantener nombres de modelos de datos (Firestore usa reflexión)
-keep class com.app.foodranker.data.model.** { *; }
# review-ktx (peticion de resena) referencia una anotacion de una version de
# play-services mas nueva que la del proyecto, y R8 aborta la build de release:
#
#   Missing class com.google.android.gms.common.annotation.NoNullnessRewrite
#   (referenced from com.google.android.play.core.ktx.ReviewManagerKtxKt...)
#
# Es una anotacion de tiempo de compilacion y no existe en ejecucion, asi que no falta
# nada de verdad: solo hay que decirle a R8 que no avise. Es la regla que propone el
# propio R8 en missing_rules.txt.
#
# Ojo: esto NO se ve compilando con `compileReleaseKotlin`, que pasa sin rechistar.
# Solo aparece en `assembleRelease`, al minificar.
-dontwarn com.google.android.gms.common.annotation.NoNullnessRewrite
