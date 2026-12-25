import groovy.json.JsonSlurper
import java.security.MessageDigest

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

// Keep the original artwork in source control for reproducible data releases.
// Generate a clean asset tree so even incremental builds omit the external PNGs.
abstract class ReaderAssets : DefaultTask() {
    @get:InputDirectory abstract val source: DirectoryProperty
    @get:InputFile abstract val checksum: RegularFileProperty
    @get:OutputDirectory abstract val output: DirectoryProperty
    @get:Inject abstract val fs: FileSystemOperations

    @TaskAction fun stage() {
        val assets = source.get().asFile
        val manifest = assets.resolve("mushaf/manifest.json")
        fun hash(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(hash(manifest) == checksum.get().asFile.readText().trim()) { "Unexpected Mushaf manifest" }
        val index = JsonSlurper().parse(manifest) as Map<*, *>
        (index["maps"] as Map<*, *>).forEach { (name, digest) ->
            check(hash(assets.resolve("mushaf/$name")) == digest) { "Mushaf map mismatch: $name" }
        }
        val pages = index["pages"] as List<*>
        for (page in 1..3) {
            check(hash(assets.resolve("mushaf/$page.png")) == (pages[page - 1] as Map<*, *>)["sha256"])
        }
        fs.sync {
            from(assets)
            exclude((4..604).map { "mushaf/$it.png" })
            into(output)
        }
    }
}

android {
    namespace = "com.muttaqien.glossaquran"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.muttaqien.glossaquran"
        if (withFirebase) resValue("string", "glossa_api_url", apiUrl.ifEmpty { "disabled" })
        minSdk = 26
        targetSdk = 35
        versionCode = 9
        versionName = "1.8.5"
    }

    sourceSets.getByName("main").assets.setSrcDirs(emptyList<String>())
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

androidComponents.onVariants { variant ->
    val readerAssets = tasks.register<ReaderAssets>("stage${variant.name.replaceFirstChar { it.uppercase() }}ReaderAssets") {
        source.set(layout.projectDirectory.dir("src/main/assets"))
        checksum.set(rootProject.layout.projectDirectory.file("tools/mushaf-2600-v1.sha256"))
    }
    variant.sources.assets?.addGeneratedSourceDirectory(readerAssets, ReaderAssets::output)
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
