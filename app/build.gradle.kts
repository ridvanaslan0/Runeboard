plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.runeboard.keyboard"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.runeboard.keyboard"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "1.8.0"
    }
    // Media assets are served as seekable content URIs for commitContent/clipboard paste.
    androidResources { noCompress += listOf("gif", "png") }
    // A release is signed with your own key when CI or your shell provides one.
    val keystore = System.getenv("KEYSTORE_FILE")
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("release") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
