# Release builds currently don't minify (see app/build.gradle.kts).
# If minification is enabled later, kotlinx.serialization needs keep rules:
# -keepattributes *Annotation*, InnerClasses
# -keep class kotlinx.serialization.** { *; }
# -keepclassmembers class com.tofu.pokedex.data.** { *** Companion; }
