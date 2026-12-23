import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

val secretsFile = rootProject.file("secrets.properties")
val secrets = Properties()
if (secretsFile.exists()) {
    secrets.load(secretsFile.inputStream())
}

android {
    namespace = "com.cfilm.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.peliselprimazo"
        minSdk = 24
        targetSdk = 35
        versionCode = 31
        versionName = "2.5.15"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "TMDB_API_KEY", "\"${secrets["TMDB_API_KEY"] ?: ""}\"")
        buildConfigField("String", "TMDB_API_KEY_2", "\"${secrets["TMDB_API_KEY_2"] ?: ""}\"")
        buildConfigField("String", "TMDB_READ_TOKEN_2", "\"${secrets["TMDB_READ_TOKEN_2"] ?: ""}\"")
        buildConfigField("String", "TMDB_API_KEY_3", "\"${secrets["TMDB_API_KEY_3"] ?: ""}\"")
        buildConfigField("String", "TMDB_READ_TOKEN_3", "\"${secrets["TMDB_READ_TOKEN_3"] ?: ""}\"")
        buildConfigField("String", "IRONSOURCE_APP_KEY", "\"${secrets["IRONSOURCE_APP_KEY"] ?: ""}\"")
        buildConfigField("String", "JELLYFIN_BASE_URL", "\"${secrets["JELLYFIN_BASE_URL"] ?: "https://app.cfilm.site/"}\"")
        buildConfigField("String", "JELLYFIN_API_KEY", "\"${secrets["JELLYFIN_API_KEY"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_LOGIN", "\"${secrets["STREAMTAPE_LOGIN"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_KEY", "\"${secrets["STREAMTAPE_KEY"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_LOGIN_SERVER2", "\"${secrets["STREAMTAPE_LOGIN_SERVER2"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_KEY_SERVER2", "\"${secrets["STREAMTAPE_KEY_SERVER2"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_LOGIN_SERVER3", "\"${secrets["STREAMTAPE_LOGIN_SERVER3"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_KEY_SERVER3", "\"${secrets["STREAMTAPE_KEY_SERVER3"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_LOGIN_SERVER4", "\"${secrets["STREAMTAPE_LOGIN_SERVER4"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_KEY_SERVER4", "\"${secrets["STREAMTAPE_KEY_SERVER4"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_LOGIN_MOVIES", "\"${secrets["STREAMTAPE_LOGIN_MOVIES"] ?: secrets["STREAMTAPE_LOGIN"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_KEY_MOVIES", "\"${secrets["STREAMTAPE_KEY_MOVIES"] ?: secrets["STREAMTAPE_KEY"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_LOGIN_SERIES", "\"${secrets["STREAMTAPE_LOGIN_SERIES"] ?: secrets["STREAMTAPE_LOGIN"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_KEY_SERIES", "\"${secrets["STREAMTAPE_KEY_SERIES"] ?: secrets["STREAMTAPE_KEY"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_LOGIN_ANIME", "\"${secrets["STREAMTAPE_LOGIN_ANIME"] ?: secrets["STREAMTAPE_LOGIN"] ?: ""}\"")
        buildConfigField("String", "STREAMTAPE_KEY_ANIME", "\"${secrets["STREAMTAPE_KEY_ANIME"] ?: secrets["STREAMTAPE_KEY"] ?: ""}\"")
        buildConfigField("String", "SUPPORT_EMAIL", "\"${secrets["SUPPORT_EMAIL"] ?: "alejandropalma058@gmail.com"}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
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
        freeCompilerArgs += listOf("-language-version=1.9", "-Xskip-metadata-version-check")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    // :shared queda en pausa (multiplataforma) y Android aún no lo usa.
    implementation(project(":core:model"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.core.splashscreen)
    
    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.material.icons.extended)
    
    // Hilt & Koin DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation("com.google.code.gson:gson:2.10.1")

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    
    // Media & Images
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.exoplayer.ima)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.cast)
    implementation(libs.play.services.cast.framework)
    implementation(libs.coil.compose)
    implementation(libs.lottie.compose)
    
    // Storage
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.paging)
    ksp(libs.androidx.room.compiler)

    // Paging
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.config)
    implementation(libs.firebase.crashlytics)
    implementation(libs.kotlinx.coroutines.play.services)

    // Ads
    implementation(libs.ironsource.sdk)
    implementation(libs.ironsource.unityads)
    implementation(libs.unity.ads)
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    testImplementation(libs.junit)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.mockito:mockito-core:5.12.0")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.4.0")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    debugImplementation(libs.androidx.ui.tooling)
}
