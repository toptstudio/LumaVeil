plugins {
    id("com.android.application")
    id("androidx.baselineprofile")
}

android {
    namespace = "com.luma.veil"
    compileSdk = 37
    enableKotlin = false

    defaultConfig {
        applicationId = "com.luma.veil"
        minSdk = 19
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    sourceSets.getByName("main") {
        manifest.srcFile("../../app/AndroidManifest.xml")
        java.setSrcDirs(listOf("../../app/src"))
        res.setSrcDirs(listOf("../../app/res"))
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        getByName("debug") {
            isMinifyEnabled = false
        }
        getByName("release") {
            isMinifyEnabled = true
            isProfileable = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                file("../../app/proguard-rules.pro")
            )
        }
        create("benchmark") {
            initWith(getByName("release"))
            isDebuggable = false
            isProfileable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
}

dependencies {
    baselineProfile(project(":macrobenchmark"))
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
}
