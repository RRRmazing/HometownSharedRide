import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localSettings = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val tencentKey = System.getenv("TENCENT_ANDROID_MAP_KEY") ?: localSettings.getProperty("tencent.map.key", "")

android {
    namespace = "cn.hometown.ride"
    compileSdk = 36
    defaultConfig {
        applicationId = "cn.hometown.ride"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["TENCENT_MAP_KEY"] = tencentKey
        buildConfigField("String", "TENCENT_MAP_KEY", "\"${tencentKey.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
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
        release { isMinifyEnabled = false }
    }
    // Keep phone acceptance data separate from an existing debug installation.
    sourceSets.getByName("deviceCheck").manifest.srcFile("src/debug/AndroidManifest.xml")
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
    implementation("com.tencent.map:tencent-map-vector-sdk:5.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.10.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.4.0-alpha04")
    androidTestImplementation("androidx.test:runner:1.8.0-alpha04")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.8.0-alpha04")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
