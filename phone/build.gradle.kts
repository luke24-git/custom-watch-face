plugins { id("com.android.application") }

android {
    namespace = "it.luca.quadrantesportivo"
    compileSdk = 37
    defaultConfig {
        applicationId = "it.luca.quadrantesportivo"
        minSdk = 30
        targetSdk = 36
        versionCode = 6
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    implementation(files("libs/samsung-health-data-api-1.1.0.aar"))
    implementation("org.jetbrains.kotlin:kotlin-parcelize-runtime:2.2.10")
    implementation("com.google.code.gson:gson:2.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}
