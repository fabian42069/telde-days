plugins {
    id("com.android.application")
}

android {
    namespace = "nl.teldedays.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "nl.teldedays.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // HTTP client that can do the WebDAV/CalDAV methods (PROPFIND, REPORT) Android's own client refuses.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
