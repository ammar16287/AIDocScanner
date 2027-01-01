# R8 rules for AI Doc Scanner (release + qa builds).

# PdfBox-Android loads fonts, encodings and filters by name at runtime.
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-dontwarn com.tom_roush.**
# Optional PdfBox dependencies we don't use (JPEG2000, BouncyCastle public-key security).
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**

# Keep line numbers so Play Console crash reports are readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
