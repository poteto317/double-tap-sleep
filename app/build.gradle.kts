plugins {
    id("com.android.application")
}

android {
    namespace = "dev.doubletapsleep"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "dev.doubletapsleep"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    implementation("androidx.activity:activity:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
