plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.zepinto.quizada"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.zepinto.quizada"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.2"
    }

    // Google Play build: `./gradlew bundleRelease -Pplay` signs the App Bundle with the upload key named by
    // quizada.upload.* in ~/.gradle/gradle.properties (outside the repo). Without -Pplay the release is signed with
    // the debug key, so the APK on GitHub keeps updating the copies people already sideloaded.
    val play = project.hasProperty("play")
    if (play) {
        signingConfigs {
            create("upload") {
                fun prop(name: String) = project.findProperty("quizada.upload.$name")?.toString()
                    ?: throw GradleException("-Pplay needs quizada.upload.$name in ~/.gradle/gradle.properties")
                storeFile = file(prop("storeFile"))
                storePassword = prop("storePassword")
                keyAlias = prop("keyAlias")
                keyPassword = prop("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (play) "upload" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.google.android.gms:play-services-nearby:19.3.0")
    // The quiz on a TV: a small web server on the host phone (shared with the other pass-the-phone games).
    implementation(project(":tvscreen"))


    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
