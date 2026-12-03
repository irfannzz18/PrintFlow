plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "com.printflow.connector"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.printflow.connector"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("com.google.zxing:core:3.5.3")
}