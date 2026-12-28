plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.zirakusa.brujula"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.zirakusa.brujula"
        minSdk = 26
        targetSdk = 36
        versionCode = 14
        versionName = "1.2.0"
    }
    buildFeatures { compose = true; buildConfig = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Signed like Stone, Luma, Calculadora, Notas and Gateway Hub (the hub recognises the same developer).
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Screenshots of the screens land in app/build/screenshots .
        unitTests.all { it.systemProperty("roborazzi.test.record", "true") }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21) } }

dependencies {
    // Ajustes compartidos de la familia (de Stone): ver familia/ y FAMILIA.md de Inicio.
    implementation(project(":familia"))
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    // Same coroutines as Stone, Luma, Calculadora and Notas (the MCP tools wait briefly for the sensor with them).
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    // «Geología»: the engine, written in Rust (its source is private; only what is compiled is here).
    implementation(files("libs/geologia.aar"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.79.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.79.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// The shared module's tests run with the app's (":app:testDebugUnitTest").
tasks.matching { it.name == "testDebugUnitTest" }.configureEach { dependsOn(":familia:testDebugUnitTest") }
