import java.net.URI
import java.util.Properties
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("kotlin-parcelize")
}

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use(::load)
    }
}

abstract class GenerateDebugNetworkSecurityConfig : DefaultTask() {
    @get:Input
    abstract val httpHost: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val host = httpHost.get()
        val domainConfig = if (host.isEmpty()) "" else """
    <domain-config cleartextTrafficPermitted="true">
        <domain includeSubdomains="false">$host</domain>
    </domain-config>"""
        val xml = outputDirectory.file("xml/debug_network_security_config.xml").get().asFile
        xml.parentFile.mkdirs()
        xml.writeText("""<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <base-config cleartextTrafficPermitted="false" />$domainConfig
</network-security-config>
""")
    }
}

val configuredServerUrl = localProperties.getProperty("serverUrl", "https://api.yamamaps.com").trim()

android {
    namespace = "com.dmcdev.yama"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.dmcdev.yama"
        minSdk = 30
        targetSdk = 36
        versionCode = 23
        versionName = "1.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val serverUrl = configuredServerUrl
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
        val supabasePublishableKey = (
                findProperty("supabasePublishableKey") as String?
                    ?: localProperties.getProperty("supabasePublishableKey")
                )
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: ""
        val escapedSupabasePublishableKey = supabasePublishableKey.replace("\"", "\\\"")
        buildConfigField(
            "String",
            "SUPABASE_PUBLISHABLE_KEY",
            "\"$escapedSupabasePublishableKey\""
        )
        val debugBuild = localProperties
            .getProperty("debugBuild", "false")
        buildConfigField("boolean", "DEBUG_BUILD", debugBuild)
        val subscriptionsEnabled = localProperties
            .getProperty("subscriptionsEnabled", "false")
            .trim()
            .equals("true", ignoreCase = true)
        buildConfigField(
            "boolean",
            "SUBSCRIPTIONS_ENABLED",
            subscriptionsEnabled.toString()
        )
        val googleProProductId = localProperties
            .getProperty("googleProProductId", "")
            .trim()
            .replace("\"", "\\\"")
        buildConfigField("String", "GOOGLE_PRO_PRODUCT_ID", "\"$googleProProductId\"")
        val googleProBasePlanId = localProperties
            .getProperty("googleProBasePlanId", "")
            .trim()
            .replace("\"", "\\\"")
        buildConfigField("String", "GOOGLE_PRO_BASE_PLAN_ID", "\"$googleProBasePlanId\"")
        val googleProOfferId = localProperties
            .getProperty("googleProOfferId", "")
            .trim()
            .replace("\"", "\\\"")
        buildConfigField("String", "GOOGLE_PRO_OFFER_ID", "\"$googleProOfferId\"")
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
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        val serverUri = URI(configuredServerUrl)
        val httpHost = if (serverUri.scheme.equals("http", ignoreCase = true)) {
            requireNotNull(serverUri.host) { "HTTP serverUrl must contain a valid host" }
                .removeSurrounding("[", "]")
        } else {
            ""
        }
        val generateConfig = tasks.register<GenerateDebugNetworkSecurityConfig>(
            "generate${variant.name.replaceFirstChar { it.uppercaseChar() }}NetworkSecurityConfig"
        ) {
            this.httpHost.set(httpHost)
        }
        variant.sources.res?.addGeneratedSourceDirectory(
            generateConfig,
            GenerateDebugNetworkSecurityConfig::outputDirectory
        )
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
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)
    implementation(libs.vico.compose)
    implementation(libs.vico.compose.m3)
    testImplementation(libs.junit)
    testImplementation(libs.androidx.paging.common)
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

    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth.kt)
    implementation(libs.supabase.postgrest.kt)
    implementation(libs.supabase.storage.kt)
    implementation(libs.supabase.realtime.kt)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor3)
    // Native Compose Markdown with existing Coil 3 image loading.
    implementation("com.mikepenz:multiplatform-markdown-renderer:0.41.0")
    implementation("com.mikepenz:multiplatform-markdown-renderer-m3:0.41.0")
    implementation("com.mikepenz:multiplatform-markdown-renderer-coil3:0.41.0")
    // Durable network-constrained acknowledgement retry.
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    implementation("com.github.yalantis:ucrop:2.2.11")

    //implementation("org.ramani-maps:ramani-maplibre:0.11.0-local.2")
    implementation("org.ramani-maps:ramani-maplibre:0.11.0") {
        exclude(group = "org.maplibre.gl", module = "android-sdk")
    }
    //implementation("org.maplibre.gl:android-plugin-offline-v9:3.0.2")
    implementation("org.maplibre.gl:android-plugin-offline-v9:3.0.2") {
        exclude(group = "org.maplibre.gl", module = "android-sdk")
    }

    // JPX 4.x still not needed here; keep existing line until map upgrade settled.
    implementation("io.jenetics:jpx:3.2.1")
    implementation("com.fasterxml.woodstox:woodstox-core:7.1.1")
    implementation("javax.xml.stream:stax-api:1.0-2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("com.android.billingclient:billing:9.1.0")
}
