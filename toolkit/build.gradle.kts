plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Use the very same signing configuration as :app, so the signature permission between the two apps works.
evaluationDependsOn(":app")

android {
    namespace = "com.smartmessages.toolkit"
    compileSdk = 35

    defaultConfig {
        val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

        applicationId = "com.smartmessages.toolkit"
        minSdk = 24
        targetSdk = 35
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
    }

    buildTypes {
        val shared = (project(":app").extensions.getByName("android") as com.android.build.api.dsl.ApplicationExtension)
            .signingConfigs.getByName("shared")
        debug { signingConfig = shared }
        release {
            isMinifyEnabled = false
            signingConfig = shared
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(project(":payments"))
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")   // org.json is only a stub in JVM unit tests
}
