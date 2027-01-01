plugins {
    id("com.android.application")
}

android {
    namespace = "studio.topt.lumaveil"
    compileSdk = 36

    defaultConfig {
        applicationId = "studio.topt.lumaveil"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
