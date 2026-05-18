# Add project specific ProGuard rules here.
-keepattributes *Annotation*
-keep class com.floxlauncher.** { *; }
-keepclassmembers class * extends androidx.lifecycle.ViewModel { <init>(...); }
