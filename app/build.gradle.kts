import com.github.jk1.license.render.CsvReportRenderer
import com.github.jk1.license.render.InventoryHtmlReportRenderer
import com.github.jk1.license.render.JsonReportRenderer
import com.github.jk1.license.render.ReportRenderer
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.github.jk1.dependency-license-report") version "3.1.6"
}

licenseReport {
    // Audit only the resolved runtime graph shipped in the release APK.
    configurations = arrayOf("releaseRuntimeClasspath")
    renderers = arrayOf<ReportRenderer>(
        InventoryHtmlReportRenderer(),
        JsonReportRenderer(),
        CsvReportRenderer(),
    )
}

val localCatalogUrlOverride = providers.gradleProperty("auralisCatalogUrl").orNull?.trim()?.takeIf { it.isNotEmpty() }
if (localCatalogUrlOverride != null) {
    require(Regex("""^http://(127\.0\.0\.1|localhost):[0-9]{1,5}(/.*)?$""").matches(localCatalogUrlOverride)) {
        "auralisCatalogUrl must be an HTTP loopback URL (127.0.0.1 or localhost)"
    }
}
val quotedLocalCatalogUrl = localCatalogUrlOverride?.let { "\"$it\"" }


ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}

val validateReleaseSigning = tasks.register("validateReleaseSigning") {
    group = "verification"
    description = "Fails closed unless a dedicated release keystore and credentials are configured."
    doLast {
        require(keystorePropertiesFile.isFile) {
            "Release signing is not configured. Supply keystore.properties locally or configure the protected CI signing secrets."
        }
        listOf("storeFile", "storePassword", "keyAlias", "keyPassword").forEach { key ->
            require(!keystoreProperties.getProperty(key).isNullOrBlank()) {
                "Release signing configuration is missing required property: $key"
            }
        }
        val configuredStore = rootProject.file(keystoreProperties.getProperty("storeFile"))
        require(configuredStore.isFile) {
            "Configured release keystore does not exist: ${configuredStore.absolutePath}"
        }
    }
}

tasks.configureEach {
    if (name == "assembleRelease" || name == "bundleRelease") {
        dependsOn(validateReleaseSigning)
    }
}

android {
    namespace = "com.auralis.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.auralis.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "0.4.0"
        vectorDrawables.useSupportLibrary = true
        buildConfigField(
            "String",
            "CATALOG_URL",
            "\"https://raw.githubusercontent.com/yusi20006-max/Auralis/main/docs/catalog.json\"",
        )
    }
    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            if (quotedLocalCatalogUrl != null) {
                buildConfigField("String", "CATALOG_URL", quotedLocalCatalogUrl)
            }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Robolectric fetches instrumented Android SDK jars at test runtime.
            // Google's Maven Central mirror avoids intermittent Central 429 rate limits.
            it.systemProperty(
                "robolectric.dependency.repo.url",
                "https://maven-central.storage-download.googleapis.com/maven2/",
            )
            it.systemProperty("robolectric.dependency.repo.id", "mavenCentralGoogleMirror")
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.00")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-session:1.8.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    val roomVersion = "2.7.2"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
