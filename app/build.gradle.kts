plugins { id("com.android.application") }

android {
    namespace = "it.luca.quadrantesportivo"
    compileSdk = 37
    defaultConfig {
        applicationId = "it.luca.quadrantesportivo"
        minSdk = 30
        targetSdk = 36
        versionCode = 4
        versionName = "1.3"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    implementation("androidx.media:media:1.7.0")
    implementation("androidx.wear.watchface:watchface-complications-data-source-ktx:1.3.0")
}