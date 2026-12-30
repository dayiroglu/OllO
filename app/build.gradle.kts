plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.dayiroglu.ollo"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dayiroglu.ollo"
        minSdk = 23
        targetSdk = 35
        val build = System.getenv("BUILD_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "0.1.$build"
    }
    // The release key lives only in the repository's secrets.
    val keyFile = System.getenv("SIGNING_KEY_FILE")
    if (keyFile != null) {
        signingConfigs.create("release") {
            storeFile = file(keyFile)
            storeType = "pkcs12"
            storePassword = System.getenv("SIGNING_PASSWORD")
            keyAlias = "ollo"
            keyPassword = System.getenv("SIGNING_PASSWORD")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }
    lint { checkReleaseBuilds = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// Offline maps (.map files); LGPL, compatible with the app's GPL.
dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("com.github.mapsforge.mapsforge:mapsforge-core:0.27.0@jar")
    implementation("com.github.mapsforge.mapsforge:mapsforge-map:0.27.0@jar")
    implementation("com.github.mapsforge.mapsforge:mapsforge-map-reader:0.27.0@jar")
    implementation("com.github.mapsforge.mapsforge:mapsforge-themes:0.27.0@jar")
    implementation("com.github.mapsforge.mapsforge:mapsforge-map-android:0.27.0@jar")
    implementation("com.caverock:androidsvg:1.4")
    // Internet radio: the system player stalls on many stations.
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
}
