# ML Kit carga sus modelos por nombre: que R8 no los toque.
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
