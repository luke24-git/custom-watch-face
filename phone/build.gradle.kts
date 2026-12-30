plugins { id("com.android.application") }

android {
    namespace = "it.luca.quadrantesportivo"
    compileSdk = 37
    defaultConfig {
        applicationId = "it.luca.quadrantesportivo"
        minSdk = 30
        targetSdk = 36
        versionCode = 5
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
}
