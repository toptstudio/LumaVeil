# Copyright (c) 2027 Topt Studio. All rights reserved.
-allowaccessmodification
-repackageclasses

-keep,allowoptimization public class * extends android.app.Activity {
    public <init>();
    protected void onCreate(...);
    protected void onStart();
    protected void onResume();
    protected void onPause();
    protected void onStop();
    protected void onDestroy();
}

-keep,allowoptimization public class * extends android.app.Service {
    public <init>();
    public void onCreate();
    public int onStartCommand(...);
    public void onDestroy();
    public android.os.IBinder onBind(...);
}

-keep,allowoptimization public class * extends android.content.BroadcastReceiver {
    public <init>();
    public void onReceive(...);
}

-keep,allowoptimization public class * extends android.view.View {
    public <init>(...);
}

-keepclassmembers,allowoptimization class * {
    public void *(android.view.View);
}

-keep,allowoptimization public class studio.topt.lumaveil.data.FilterSettings {
    public <init>(...);
    public <fields>;
    public <methods>;
}

-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}

-assumenosideeffects class java.io.PrintStream {
    public void println(...);
}

-printusage .build/reports/removed-code.txt
-printmapping .build/reports/mapping.txt
