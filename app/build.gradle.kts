import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}
val versions = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val releaseName = versions.getProperty("versionName")
val stageName = versions.getProperty("stage")
val releaseCode = versions.getProperty("versionCode").toInt()
require(releaseCode > 0 && releaseName.matches(Regex("[0-9]+[.][0-9]+[.][0-9]+")) && stageName.matches(Regex("stage[0-9]+")))
val repoName = "woinjun/MedTrack"
    .takeIf { it.matches(Regex("[A-Za-z0-9-]+/[A-Za-z0-9_.-]+")) }.orEmpty()
val notes = rootProject.file("CHANGELOG.md")
val packagedNotes = tasks.register<Sync>("packageVersionNotes") {
    from(notes)
    into(layout.buildDirectory.dir("generated/versionNotes"))
    inputs.property("version", "$releaseName-$stageName")
    doFirst {
        check(notes.readLines().first { it.startsWith("## ") } == "## $releaseName-$stageName") {
            "Update CHANGELOG.md for version.properties"
        }
    }
}
android {
    namespace = "com.medtrack.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.medtrack.app"
        manifestPlaceholders["medtrackLabel"] = "@string/app_name"
        minSdk = 29
        targetSdk = 35
        versionCode = releaseCode
        versionName = releaseName
        buildConfigField("String", "REPOSITORY", "\"$repoName\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/versionNotes"))
    buildTypes {
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-$stageName" }
        release {
            if (providers.gradleProperty("mochiPreview").orNull == "true") {
                applicationIdSuffix = ".mochi"
                versionNameSuffix = "-mochi"
                signingConfig = signingConfigs.getByName("debug")
                manifestPlaceholders["medtrackLabel"] = "Medtrack · 预览"
            }
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android.txt"),"proguard-rules.pro")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
}
tasks.named("preBuild") { dependsOn(packagedNotes) }
dependencies {
    implementation(project(":feature:main"))
    implementation(project(":core:designsystem"))
    implementation(project(":data"))
    implementation(libs.androidx.core)
    implementation(libs.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.lifecycle.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp)
    testImplementation(project(":core:database"))
    testImplementation(libs.room.runtime)
    testImplementation(libs.coroutines)
    testImplementation(libs.robolectric)
    testImplementation(libs.test.core)
    testImplementation(libs.compose.test)
    debugImplementation(libs.compose.test.manifest)
}

// Keep the two Robolectric Android runtimes and Compose test activities within a bounded worker.
tasks.withType<Test>().configureEach {
    maxHeapSize = "1536m"
    forkEvery = 4
}
