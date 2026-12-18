plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.shadowbyte.inthistown"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.shadowbyte.inthistown"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
}
