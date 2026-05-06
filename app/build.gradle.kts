import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    id("kotlin-parcelize")
}

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use(::load)
    }
}

android {
    namespace = "com.dmcdev.yama"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.dmcdev.yama"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val serverUrl = localProperties
            .getProperty("serverUrl", "http://127.0.0.1:8080")
            .replace("\"", "\\\"")
        buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
        val googleWebClientId = (
                findProperty("googleWebClientId") as String?
                    ?: localProperties.getProperty("googleWebClientId")
                )
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: ""
        val escapedGoogleWebClientId = googleWebClientId.replace("\"", "\\\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$escapedGoogleWebClientId\"")
        val debugBuild = localProperties
            .getProperty("debugBuild", "false")
        buildConfigField("boolean", "DEBUG_BUILD", debugBuild)
        val maxOfflineRegionTileCount = localProperties
            .getProperty("maxOfflineRegionTileCount", "5000")
            .trim()
        buildConfigField("int", "MAX_OFFLINE_REGION_TILE_COUNT", maxOfflineRegionTileCount)
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.play.services.location)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation(libs.androidx.compose.runtime)
    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    implementation("androidx.navigation:navigation-compose:2.9.4")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation(libs.googleid)

    implementation("org.ramani-maps:ramani-maplibre:0.10.0")
    implementation("org.maplibre.gl:android-plugin-offline-v9:3.0.2")
    // JPX 4.x now targets newer Java runtimes; 3.2.1 is the latest line that still matches this app's Java 17 toolchain.
    implementation("io.jenetics:jpx:3.2.1")
    implementation("com.fasterxml.woodstox:woodstox-core:7.1.1")
    implementation("javax.xml.stream:stax-api:1.0-2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
}
