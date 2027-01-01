import java.util.Properties

plugins { alias(libs.plugins.android.library); alias(libs.plugins.kotlin.android); alias(libs.plugins.hilt); alias(libs.plugins.ksp) }
android {
    namespace = "com.medtrack.data"
    compileSdk = 35
    buildFeatures { buildConfig = true }
    defaultConfig {
        minSdk = 29
        val release = Properties().apply {
            rootProject.file("version.properties").inputStream().use { load(it) }
        }.getProperty("versionName")
        buildConfigField("String", "BACKUP_APP_VERSION", "\"$release\"")
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(libs.okhttp)
    api(project(":core:model"))
    api(project(":core:database"))
    api(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.coroutines)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
}
