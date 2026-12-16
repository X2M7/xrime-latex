plugins {
    id("com.android.application") version "9.4.1"
}

android {
    namespace = "com.x2m7.xrime.latex"
    compileSdk {
        version = release(37) { minorApiLevel = 0 }
    }
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.x2m7.xrime.latex"
        minSdk = 21
        targetSdk = 37
        versionCode = 2
        versionName = "1.0.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
