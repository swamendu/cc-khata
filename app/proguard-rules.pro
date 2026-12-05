# Keep line numbers for readable crash reports.
-keepattributes SourceFile,LineNumberTable

# ---------------------------------------------------------------- ML Kit
# ML Kit builds its object graph by reflection at runtime, from class names it
# looks up itself. R8 cannot see those references, so it renames and strips the
# classes, and the app dies on first launch before any of our code runs:
#
#   Unable to get provider com.google.mlkit.common.internal.MlKitInitProvider:
#   Unsatisfied dependency for component ... class ao0
#
# This never showed up under AGP 8.2, whose R8 was gentler. It is a release-only
# crash: the debug build is not minified, so it starts normally.
#
# Keeping the whole of mlkit plus the GMS internal packages it injects from is
# blunt, but these are the classes the scanner cannot work without, and the
# previous narrower rules (vision.codescanner, vision.barcode) missed
# mlkit.common, where the failing provider lives.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.internal.mlkit_**

# The barcode scanner's entry points are also reached by name.
-keep class com.google.mlkit.vision.codescanner.** { *; }
-keep class com.google.mlkit.vision.barcode.** { *; }

# ---------------------------------------------------------------- PDFBox
# PDFBox builds COS objects and fonts by reflection from names inside the file, so R8 cannot
# see what it needs. Same class of failure as the ML Kit provider at PP-0.2.1: the app died at
# launch on the minified build only. Kept whole rather than narrowed.
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.apache.**
