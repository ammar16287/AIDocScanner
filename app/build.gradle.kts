import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.ammar.aiscanner"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ammar.aiscanner"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "1.2"

        // AdMob IDs: put your real ones in admob.properties (see admob.properties.example).
        // Without that file, Google's official TEST ids are used, which never pay out.
        val admob = Properties().apply {
            val f = rootProject.file("admob.properties")
            if (f.exists()) f.inputStream().use { load(it) }
        }
        fun ad(key: String, test: String) = admob.getProperty(key)?.takeIf { it.isNotBlank() } ?: test
        manifestPlaceholders["admobAppId"] = ad("appId", "ca-app-pub-3940256099942544~3347511713")
        buildConfigField("String", "ADMOB_BANNER_ID", "\"${ad("bannerId", "ca-app-pub-3940256099942544/9214589741")}\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"${ad("interstitialId", "ca-app-pub-3940256099942544/1033173712")}\"")
        buildConfigField("boolean", "ADMOB_REAL_IDS", admob.getProperty("appId").isNullOrBlank().not().toString())
    }

    val keystoreProps = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        create("release") {
            if (keystoreProps.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    // Always Google's test ads outside release: clicking your own live ads can get an AdMob account banned.
    fun com.android.build.api.dsl.ApplicationBuildType.useTestAds() {
        buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
    }

    buildTypes {
        debug {
            // Installs next to the Play version.
            applicationIdSuffix = ".debug"
            useTestAds()
        }
        release {
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
            // R8: removes unused code from the app and its libraries, and unused resources.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // Same shrinking as release but with test ads and installable next to it: for testing the
        // minified app (PDF, encryption, translation...) before uploading.
        create("qa") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".qa"
            matchingFallbacks += "release"
            useTestAds()
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    packaging {
        // Post-quantum crypto tables pulled in by PdfBox's BouncyCastle; PDF encryption doesn't use them.
        resources.excludes += "org/bouncycastle/pqc/**"
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.4")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Thumbnails
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Capture: camera, AI edge detection, auto-capture, crop, filters, gallery import
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0-beta1")
    // OCR (on-device, bundled model)
    // Unbundled: the OCR engine comes from Google Play services instead of shipping in the app (~10 MB less)
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // PDF writing: searchable text layer + password protection
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // Ads + consent (GDPR / US states) via Google's User Messaging Platform
    implementation("com.google.android.gms:play-services-ads:24.4.0")
    implementation("com.google.android.ump:user-messaging-platform:3.2.0")
    // On-device translation + language detection
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.android.gms:play-services-mlkit-language-id:17.0.0")
    // Google sign-in authorization for Drive backup
    implementation("com.google.android.gms:play-services-auth:21.3.0")

    // Local library
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")

    testImplementation("junit:junit:4.13.2")
    ksp("androidx.room:room-compiler:2.6.1")
}
