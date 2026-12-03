# Firebase and MapLibre publish consumer rules. Keep Android components that are
# instantiated by framework name and preserve useful source information.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keep class com.harun.universite_degerlendirme.PusulApplication { *; }
