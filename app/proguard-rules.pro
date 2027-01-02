# Remove unused dependency code (notably unused extended Compose icons).
# Keep names and application entry points stable for Room, error logs and upgrades.
-dontobfuscate
-dontoptimize
-keep class com.medtrack.** { *; }
-keepattributes SourceFile,LineNumberTable
