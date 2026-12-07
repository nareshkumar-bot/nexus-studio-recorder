-repackageclasses 'o'
-allowaccessmodification
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

-keep class com.nexus.studiorecorder.MainActivity { *; }
-keep class com.nexus.studiorecorder.ScreenshotProxyActivity { *; }
-keep class com.nexus.studiorecorder.service.ScreenRecordService { *; }
-keep class com.nexus.studiorecorder.service.FloatingOverlayService { *; }
-keep class com.nexus.studiorecorder.service.FacecamOverlayService { *; }

-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class com.android.billingclient.** { *; }
-dontwarn com.google.**
-dontwarn com.android.billingclient.**

-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
}
