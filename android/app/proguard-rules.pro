# Keep OpenCV JNI entry points and native methods when shrinking release builds.
-keep class org.opencv.android.OpenCVLoader { public <methods>; }
-keepclasseswithmembernames,includedescriptorclasses class org.opencv.** {
    native <methods>;
}
-dontwarn org.opencv.**
