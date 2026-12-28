import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// GIPHY API key: process environment, then -PGIPHY_API_KEY / gradle.properties, then
// local.properties (gitignored). An empty value builds the offline-only panels; no key
// is ever stored in the repository.
fun buildSecret(name: String): String {
    System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    (project.findProperty(name) as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    val file = rootProject.file("local.properties")
    if (file.isFile) {
        val properties = Properties()
        file.inputStream().use { properties.load(it) }
        properties.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    }
    return ""
}

val giphyApiKey = buildSecret("GIPHY_API_KEY")
val giphyProxyUrl = buildSecret("GIPHY_PROXY_URL")
// With a proxy URL the GIPHY key stays on the proxy and is never compiled into the APK.
val bundledGiphyKey = if (giphyProxyUrl.isEmpty()) giphyApiKey else ""

android {
    namespace = "com.runeboard.keyboard"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.runeboard.keyboard"
        minSdk = 26
        targetSdk = 35
        versionCode = 15
        versionName = "2.0.0"
        buildConfigField(
            "String",
            "GIPHY_API_KEY",
            "\"${bundledGiphyKey.replace("\\", "\\\\").replace("\"", "\\\"")}\"",
        )
        buildConfigField(
            "String",
            "GIPHY_PROXY_URL",
            "\"${giphyProxyUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"",
        )
        // The Rust engine is built for these ABIs by rust/build-android.sh.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    buildFeatures { buildConfig = true }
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
    // JVM tests exercise the real org.json parser; Android already ships org.json at runtime.
    testImplementation("org.json:json:20240303")
}
