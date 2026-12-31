# Started by name from the shell.
-keep class com.glintwork.app.HelperMain { public static void main(java.lang.String[]); }
# From Pixel Halo: libadb loads these by name.
-keep class org.conscrypt.** { *; }
-keep class org.bouncycastle.** { *; }
-keep class io.github.muntashirakon.** { *; }
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn io.github.muntashirakon.**
