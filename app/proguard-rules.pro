# Copyright (c) 2027 Topt Studio. All rights reserved.
# R8 release mode performs shrinking, optimization, and obfuscation.
-allowaccessmodification

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

-keep,allowoptimization class studio.topt.lumaveil.MainActivity {
    public <init>();
    *** on*(...);
}

-keep,allowoptimization class studio.topt.lumaveil.overlay.OverlayService {
    public <init>();
    *** on*(...);
}

-keepclassmembers,allowoptimization class * extends android.app.Activity {
    public void *(android.view.View);
}

-printusage .build/reports/removed-code.txt
-printmapping .build/reports/mapping.txt
