# Do not move API-specific types into entry points loaded on older Android versions.
# Obfuscation and removal of unreachable code remain allowed.
-keep,allowshrinking,allowobfuscation class com.sandrox.fluvetro.OpticalRenderer { *; }
-keep,allowshrinking,allowobfuscation class com.sandrox.fluvetro.OpticalRenderer$* { *; }
-keep,allowshrinking,allowobfuscation class com.sandrox.fluvetro.ThermalPolicy { *; }
-keep,allowshrinking,allowobfuscation class com.sandrox.fluvetro.SurfaceBackdrop { *; }
-keep,allowshrinking,allowobfuscation class com.sandrox.fluvetro.SurfaceBackdrop$* { *; }
