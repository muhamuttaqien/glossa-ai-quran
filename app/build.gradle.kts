import groovy.json.JsonSlurper

// A clean checkout builds the offline reader without Firebase credentials or plugins.
buildscript {
    if (file("google-services.json").isFile) {
        repositories { google(); mavenCentral() }
        dependencies { classpath("com.google.gms:google-services:4.4.4") }
    }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val firebaseConfig = file("google-services.json")
val withFirebase = firebaseConfig.isFile
// Explicit opt-in for a verified deployment. A Firebase config alone enables only sign-in.
val localEndpoint = providers.fileContents(rootProject.layout.projectDirectory.file("glossa-api-url.local"))
val apiUrl = providers.gradleProperty("glossaApiUrl")
    .orElse(localEndpoint.asText.map { it.trim() })
    .orNull.orEmpty()
require(withFirebase || apiUrl.isEmpty()) { "Glossa API requires app/google-services.json" }
if (withFirebase) {
    val config = JsonSlurper().parse(firebaseConfig) as Map<*, *>
    require((config["project_info"] as? Map<*, *>)?.get("project_id") == "glossa-ai-quran") {
        "Use the Glossa Firebase Android configuration in app/google-services.json."
    }
    val number = (config["project_info"] as Map<*, *>)["project_number"].toString()
    require(apiUrl.isEmpty() || (number.matches(Regex("[0-9]+")) &&
        apiUrl == "https://glossa-api-$number.asia-southeast2.run.app")) {
        "Use the verified Glossa Cloud Run URL for this Firebase project"
    }
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.muttaqien.glossaquran"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.muttaqien.glossaquran"
        if (withFirebase) resValue("string", "glossa_api_url", apiUrl.ifEmpty { "disabled" })
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "1.6.4"
    }

    sourceSets.getByName("main").java.srcDir(
        if (withFirebase) "src/firebase/java" else "src/standalone/java"
    )
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    if (withFirebase) {
        implementation(platform("com.google.firebase:firebase-bom:33.16.0"))
        implementation("com.google.firebase:firebase-auth")
        implementation("androidx.credentials:credentials:1.3.0")
        implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
        implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
