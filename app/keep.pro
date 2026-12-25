# Names stay readable, so the problem log can say where a fault happened
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
-keep class net.zetetic.database.** { *; }
