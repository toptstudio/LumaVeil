# Copyright (c) 2027 Topt Studio. All rights reserved.
# R8 release mode performs shrinking, optimization, and obfuscation.
-allowaccessmodification
-repackageclasses

-keep,allowoptimization class studio.topt.lumaveil.MainActivity {
    public <init>();
    *** on*(...);
}

-keep,allowoptimization class studio.topt.lumaveil.overlay.OverlayService {
    public <init>();
    *** on*(...);
}

-printusage .build/reports/removed-code.txt
-printmapping .build/reports/mapping.txt
