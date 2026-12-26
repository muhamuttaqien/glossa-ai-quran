import groovy.json.JsonSlurper
import java.security.MessageDigest
import java.net.URI
import java.net.HttpURLConnection
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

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

// Use the same EveryAyah recordings as normal playback. Cache by digest
// outside the checkout so clean builds can reuse already verified audio.
abstract class FatihahAssets : DefaultTask() {
    @get:InputFile abstract val checksums: RegularFileProperty
    @get:OutputDirectory abstract val output: DirectoryProperty
    @get:Internal abstract val cache: DirectoryProperty
    @get:Internal abstract val offline: Property<Boolean>

    private fun matches(file: File, expected: String): Boolean =
        file.isFile && file.length() in 512L..2_000_000L &&
            MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                .joinToString("") { "%02x".format(it) } == expected

    private fun fetch(path: String, file: File, expected: String) {
        if (matches(file, expected)) return
        check(!offline.get()) { "Build online once to cache Al-Fatihah ($path)." }
        file.parentFile.mkdirs()
        repeat(3) { attempt ->
            val temp = File.createTempFile("ayah-", ".part", file.parentFile)
            val connection = URI("https://everyayah.com/data/$path").toURL().openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 12_000
                connection.readTimeout = 20_000
                if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
                connection.inputStream.use { temp.writeBytes(it.readNBytes(2_000_001)) }
                check(matches(temp, expected)) { "Unexpected Al-Fatihah recording: $path" }
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                return
            } catch (e: IOException) {
                if (attempt == 2) throw GradleException("Could not fetch Al-Fatihah ($path)", e)
                Thread.sleep(1000L shl attempt)
            } finally {
                connection.disconnect()
                temp.delete()
            }
        }
    }

    @TaskAction fun stage() {
        val targets = checksums.get().asFile.readLines().map { line ->
            val (digest, path) = line.split("  ")
            require(digest.matches(Regex("[0-9a-f]{64}")))
            require(path.matches(Regex("[A-Za-z0-9_-]+/00100[1-7][.]mp3")))
            path to digest
        }.toMap()
        check(targets.size == 42 && targets.keys.groupBy { it.substringBefore('/') }.size == 6)
        val dest = output.get().asFile
        if (dest.exists()) check(dest.deleteRecursively())
        targets.forEach { (path, digest) ->
            val file = cache.file("$digest.mp3").get().asFile
            fetch(path, file, digest)
            file.copyTo(dest.resolve(path))
        }
    }
}

val fatihahAssets = tasks.register<FatihahAssets>("prepareFatihahAudio") {
    checksums.set(rootProject.layout.projectDirectory.file("tools/fatihah.sha256"))
    cache.set(gradle.gradleUserHomeDir.resolve("caches/glossa/fatihah"))
    offline.set(gradle.startParameter.isOffline)
    output.set(layout.buildDirectory.dir("generated/fatihahAudio"))
}

// Keep the original artwork in source control for reproducible data releases.
// Generate a clean asset tree so even incremental builds omit the external PNGs.
abstract class ReaderAssets : DefaultTask() {
    @get:InputDirectory abstract val audio: DirectoryProperty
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
            from(audio) { into("fatihah") }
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
        versionCode = 11
        versionName = "1.8.6"
    }

    sourceSets.getByName("main").assets.setSrcDirs(emptyList<String>())
    sourceSets.getByName("main").java.srcDir(
        if (withFirebase) "src/firebase/java" else "src/standalone/java"
    )
    // The in-app language picker works offline, independently of the system locale.
    bundle { language { enableSplit = false } }
    androidResources { noCompress += "mp3" }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

androidComponents.onVariants { variant ->
    val readerAssets = tasks.register<ReaderAssets>("stage${variant.name.replaceFirstChar { it.uppercase() }}ReaderAssets") {
        audio.set(fatihahAssets.flatMap { it.output })
        source.set(layout.projectDirectory.dir("src/main/assets"))
        checksum.set(rootProject.layout.projectDirectory.file("tools/mushaf-2600-v1.sha256"))
    }
    variant.sources.assets?.addGeneratedSourceDirectory(readerAssets, ReaderAssets::output)
}

dependencies {
    if (withFirebase) {
        implementation(platform("com.google.firebase:firebase-bom:33.16.0"))
        implementation("com.google.firebase:firebase-auth")
        implementation("com.google.android.gms:play-services-base:18.3.0")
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
