# Keep the app entry points and the classes referenced from XML/manifest.
-keep class com.zhouxianglh.gallery.GalleryApp { *; }
-keep class com.zhouxianglh.gallery.MainActivity { *; }

# MediaStore / ExoPlayer / Coil all ship consumer rules, so nothing extra is
# needed for them. Keep generic signatures that reflection-based libraries use.
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

# Compose keeps its own rules; only silence warnings for optional APIs.
-dontwarn kotlinx.coroutines.**
