# Keep only the Android components referenced by the manifest.
-allowaccessmodification
-repackageclasses

-keep,allowoptimization public class com.luma.veil.MainActivity {
    public <init>();
    protected void onCreate(...);
    protected void onResume();
}

-keep,allowoptimization public class com.luma.veil.overlay.OverlayService {
    public <init>();
    public void onCreate();
    public int onStartCommand(...);
    public void onDestroy();
    public android.os.IBinder onBind(...);
}
