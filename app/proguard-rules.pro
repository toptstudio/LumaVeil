# Android-instantiated entry points must retain their class and lifecycle method names.
-keep,allowoptimization class com.luma.veil.MainActivity {
    public <init>();
    protected void onCreate(android.os.Bundle);
    protected void onResume();
    protected void onPause();
    protected void onNewIntent(android.content.Intent);
    public void onRequestPermissionsResult(int, java.lang.String[], int[]);
}

-keep,allowoptimization class com.luma.veil.SettingsActivity {
    public <init>();
    protected void onCreate(android.os.Bundle);
    protected void onResume();
}

-keep,allowoptimization class com.luma.veil.DisplayGuideActivity {
    public <init>();
    protected void onCreate(android.os.Bundle);
    protected void onResume();
}

-keep,allowoptimization class com.luma.veil.OverlayService {
    public <init>();
    public void onCreate();
    public int onStartCommand(android.content.Intent, int, int);
    public void onDestroy();
    public android.os.IBinder onBind(android.content.Intent);
}

-keep,allowoptimization class com.luma.veil.PauseTileService {
    public <init>();
    public void onStartListening();
    public void onClick();
}

-keep,allowoptimization class com.luma.veil.VolumeSafetyAccessibilityService {
    public <init>();
    public void onServiceConnected();
    protected boolean onKeyEvent(android.view.KeyEvent);
    public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent);
    public void onInterrupt();
    public boolean onUnbind(android.content.Intent);
    public void onDestroy();
}

# Keep runtime annotation metadata needed by framework/tooling inspection.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
