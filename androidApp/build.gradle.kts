plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    jvmToolchain(17)
}

android {
    namespace = "com.violinsheet.android"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.violinsheet"
        minSdk = 33
        targetSdk = 36
        versionCode = 100
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["appLabel"] = "Violin Sheet"
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["appLabel"] = "Violin Sheet (dev)"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}

dependencies {
    implementation(project(":feature:viewer"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:annotation"))
    implementation(compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.uiautomator)
    implementation(libs.lifecycle.viewmodel.compose)
}
