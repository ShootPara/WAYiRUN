import java.time.ZonedDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipFile
import java.util.Properties
import java.security.MessageDigest
import groovy.json.JsonOutput

val ownerSigningPropertiesFile = rootProject.file("../private-signing/signing.local.properties")
val ownerSigningProperties = Properties().apply {
    if (ownerSigningPropertiesFile.isFile) ownerSigningPropertiesFile.inputStream().use(::load)
}
val ownerSigningKeys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
val ownerSigningConfigured = ownerSigningPropertiesFile.isFile &&
    ownerSigningKeys.all { !ownerSigningProperties.getProperty(it).isNullOrBlank() }

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.example.runningapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.unopenedparachute.wayirun"
        minSdk = 28
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (ownerSigningConfigured) {
            create("ownerRelease") {
                storeFile = file(ownerSigningProperties.getProperty("storeFile"))
                storePassword = ownerSigningProperties.getProperty("storePassword")
                keyAlias = ownerSigningProperties.getProperty("keyAlias")
                keyPassword = ownerSigningProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            versionNameSuffix = "-dev"
            buildConfigField("String", "APP_ENVIRONMENT", "\"development\"")
            buildConfigField("String", "API_ORIGIN", "\"https://wayirun-dev.unopenedparachute.workers.dev\"")
            buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"933230558080-ko4r7v0kmhip4i0n7u32diaimv1in73q.apps.googleusercontent.com\"")
            buildConfigField("String", "GOOGLE_ANDROID_CLIENT_ID", "\"933230558080-8o82hopmd4ibnt2fllqpr8252lg3q44t.apps.googleusercontent.com\"")
            buildConfigField("boolean", "PRODUCTION_READY", "false")
        }
        release {
            if (ownerSigningConfigured) signingConfig = signingConfigs.getByName("ownerRelease")
            buildConfigField("String", "APP_ENVIRONMENT", "\"production\"")
            buildConfigField("String", "API_ORIGIN", "\"https://wayirun.slopcopy.com\"")
            buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"933230558080-hlnp4ooq98sdv67ed6ok4fo9buhie0ll.apps.googleusercontent.com\"")
            buildConfigField("String", "GOOGLE_ANDROID_CLIENT_ID", "\"933230558080-l6iica70or7astsl7er2sq6h1pt5alr2.apps.googleusercontent.com\"")
            buildConfigField("boolean", "PRODUCTION_READY", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
}

tasks.register("validateOwnerReleaseSigning") {
    group = "verification"
    description = "Fails unless the ignored owner-controlled release signing configuration is complete."
    doLast {
        check(ownerSigningPropertiesFile.isFile) {
            "Missing ignored private-signing/signing.local.properties; structural assembleRelease remains available."
        }
        val missing = ownerSigningKeys.filter { ownerSigningProperties.getProperty(it).isNullOrBlank() }
        check(missing.isEmpty()) { "Incomplete owner release signing configuration; missing: ${missing.joinToString()}" }
        val configuredStore = file(ownerSigningProperties.getProperty("storeFile"))
        check(configuredStore.isFile) { "Configured owner release keystore does not exist." }
    }
}

tasks.register("assembleSignedRelease") {
    group = "build"
    description = "Builds the release APK only when owner-controlled signing is configured outside Git."
    dependsOn("validateOwnerReleaseSigning", "verifyProductionReadiness")
    val apk = layout.buildDirectory.file("outputs/apk/release/app-release.apk")
    val versionCode = android.defaultConfig.versionCode!!
    val versionName = android.defaultConfig.versionName!!
    val applicationId = android.defaultConfig.applicationId!!
    val publicApk = rootProject.file("../WAYiRUN.apk")
    val feed = rootProject.file("../wayirun-update.json")
    inputs.file(apk)
    inputs.property("versionCode", versionCode)
    inputs.property("versionName", versionName)
    inputs.property("packageName", applicationId)
    outputs.files(publicApk, feed)
    doLast {
        apk.get().asFile.copyTo(publicApk, overwrite = true)
        val hash = MessageDigest.getInstance("SHA-256").digest(publicApk.readBytes()).joinToString("") { "%02x".format(it) }
        feed.writeText(JsonOutput.toJson(mapOf("packageName" to applicationId, "versionCode" to versionCode,
            "versionName" to versionName, "size" to publicApk.length(), "sha256" to hash)) + "\n")
    }
}

androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        variant.applicationId.set("com.example.runningapp.debug")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.camera:camera-camera2:1.5.3")
    implementation("androidx.camera:camera-lifecycle:1.5.3")
    implementation("androidx.camera:camera-view:1.5.3")
    implementation("androidx.health.connect:connect-client:1.1.0")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    androidTestImplementation("androidx.room:room-testing:2.8.4")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.2")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    add("kspDebug", "androidx.room:room-compiler:2.8.4")
    add("kspRelease", "androidx.room:room-compiler:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:rules:1.7.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.08.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("junit:junit:4.13.2")
    implementation(platform("androidx.compose:compose-bom:2025.08.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3")
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

// Name the actual packaged artifact so tooling and handoff use the same APK.
// AGP 8.13 has no public VariantOutput.outputFileName; keep this pinned-AGP bridge local.
android.applicationVariants.all {
    if (buildType.name == "debug") {
        val stamp = ZonedDateTime.now(ZoneId.of("America/New_York"))
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss_z"))
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName = "WAYiRUN-$stamp.apk"
        }
    }
}

tasks.register("verifyProductionReadiness") {
    group = "verification"
    description = "Rejects a release artifact that still contains placeholders or development identity/configuration."
    dependsOn("assembleRelease")
    doLast {
        val releaseDirectory = layout.buildDirectory.dir("outputs/apk/release").get().asFile
        val releaseApk = listOf(
            releaseDirectory.resolve("app-release.apk"),
            releaseDirectory.resolve("app-release-unsigned.apk"),
        ).firstOrNull { it.isFile }
        checkNotNull(releaseApk) { "Release APK not found in $releaseDirectory" }
        val entries = ZipFile(releaseApk).use { zip ->
            zip.entries().asSequence().filterNot { it.isDirectory }.joinToString("\n") { entry ->
                zip.getInputStream(entry).use { it.readBytes().toString(Charsets.ISO_8859_1) }
            }
        }
        val problems = buildList {
            if ("__PRODUCTION_GOOGLE_WEB_CLIENT_ID_MILESTONE_7__" in entries) add("production Web OAuth placeholder remains")
            if ("__PRODUCTION_GOOGLE_ANDROID_CLIENT_ID_MILESTONE_7__" in entries) add("production Android OAuth placeholder remains")
            if ("933230558080-ko4r7v0kmhip4i0n7u32diaimv1in73q.apps.googleusercontent.com" in entries) add("development Web OAuth identifier is packaged")
            if ("933230558080-8o82hopmd4ibnt2fllqpr8252lg3q44t.apps.googleusercontent.com" in entries) add("development Android OAuth identifier is packaged")
            if ("wayirun-dev.unopenedparachute.workers.dev" in entries) add("development Worker hostname is packaged")
            if ("com.example.runningapp.debug" in entries) add("debug application ID is packaged")
            if ("https://wayirun.slopcopy.com" !in entries) add("production API origin is absent")
            if ("com.unopenedparachute.wayirun" !in entries) add("production application ID is absent")
            if ("development" in entries) add("development environment marker is packaged")
        }
        check(problems.isEmpty()) { "Release is not production-ready:\n- ${problems.joinToString("\n- ")}" }
    }
}
