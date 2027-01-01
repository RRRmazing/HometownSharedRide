import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localSettings = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val amapKey = System.getenv("AMAP_ANDROID_KEY") ?: localSettings.getProperty("amap.android.key", "")

android {
    namespace = "cn.hometown.ride"
    compileSdk = 36
    defaultConfig {
        applicationId = "cn.hometown.ride"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.5.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["AMAP_ANDROID_KEY"] = amapKey
        buildConfigField("String", "AMAP_ANDROID_KEY", "\"${amapKey.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
        buildConfigField("boolean", "ISOLATED_DEMO", "false")
    }
    buildFeatures { compose = true; buildConfig = true }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        create("deviceCheck") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".devicecheck"
            versionNameSuffix = "-devicecheck"
            matchingFallbacks += listOf("debug")
        }
        create("phoneAcceptance") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".acceptance130"
            versionNameSuffix = "-acceptance"
            matchingFallbacks += listOf("debug")
            manifestPlaceholders["AMAP_ANDROID_KEY"] = ""
            buildConfigField("String", "AMAP_ANDROID_KEY", "\"\"")
        }
        release { isMinifyEnabled = false }
        create("classroom") {
            initWith(getByName("release"))
            applicationIdSuffix = ".devicecheck"
            versionNameSuffix = "-classroom"
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            buildConfigField("boolean", "ISOLATED_DEMO", "true")
        }
        create("classroomArm64") {
            initWith(getByName("classroom"))
            versionNameSuffix = "-classroom-arm64"
            ndk { abiFilters += "arm64-v8a" }
            matchingFallbacks += listOf("classroom", "release")
        }
    }
    // Keep phone acceptance data separate from an existing debug installation.
    sourceSets.getByName("deviceCheck").manifest.srcFile("src/debug/AndroidManifest.xml")
    sourceSets.getByName("phoneAcceptance").manifest.srcFile("src/debug/AndroidManifest.xml")
    testBuildType = providers.gradleProperty("rideTestBuildType").getOrElse("debug")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    dependencyLocking { lockAllConfigurations() }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.amap.api:3dmap-location-search:11.3.100_loc11.3.101_sea9.8.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.10.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.4.0-alpha04")
    androidTestImplementation("androidx.test:runner:1.8.0-alpha04")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.8.0-alpha04")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    add("deviceCheckImplementation", "androidx.compose.ui:ui-test-manifest")
}
