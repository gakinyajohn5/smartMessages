plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.smartmessages.app"
    compileSdk = 35

    // Same signing key on every build, so a new APK installs over the old one (no uninstall needed).
    signingConfigs {
        create("shared") {
            storeFile = file("smartmessages.keystore")
            storePassword = "smartmessages"
            keyAlias = "smartmessages"
            keyPassword = "smartmessages"
        }
    }

    defaultConfig {
        // GitHub numbers every build (1, 2, 3...). Android only accepts an update with a higher number.
        val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

        applicationId = "com.smartmessages.app"
        minSdk = 24
        targetSdk = 35
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        buildConfigField("int", "BUILD_NUMBER", "$buildNumber")

        // Supabase connection for access codes. Set SUPABASE_URL and SUPABASE_ANON_KEY in
        // gradle.properties / environment (GitHub: repository secrets). Blank = access codes switched off.
        fun cfg(name: String) =
            providers.gradleProperty(name).orElse(providers.environmentVariable(name)).orElse("").get().trim()
        buildConfigField("String", "SUPABASE_URL", "\"${cfg("SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${cfg("SUPABASE_ANON_KEY")}\"")
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("shared") }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("shared")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// The Toolkit app travels inside this app: build it first, copy its APK into the assets, then build Messages.
// (:app depends on the Toolkit's build output only; :toolkit never depends on :app.)
val toolkitAssetsDir = layout.buildDirectory.dir("generated/toolkitAssets")
val copyToolkitApk by tasks.registering(Copy::class) {
    dependsOn(":toolkit:assembleDebug")
    from(project(":toolkit").layout.buildDirectory.dir("outputs/apk/debug")) {
        include("*.apk")
        rename { "SmartToolkit.apk" }
    }
    into(toolkitAssetsDir)
}
android.sourceSets.getByName("main").assets.srcDir(toolkitAssetsDir)
tasks.matching { it.name == "mergeDebugAssets" }.configureEach { dependsOn(copyToolkitApk) }

dependencies {
    implementation(project(":payments"))
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
