plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.zepinto.apneia"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.zepinto.apneia"
        minSdk = 26
        targetSdk = 36
        versionCode = 16
        versionName = "0.10.3"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // ./gradlew testDebugUnitTest --tests '*FilmTest*' -Pfilm=0 draws the bot's run from checkpoint 0 into screens/
        unitTests.all { t ->
            t.maxHeapSize = "1500m"
            t.systemProperty("film", project.findProperty("film")?.toString() ?: "")
            t.systemProperty("filmDir", rootProject.file("screens").path)
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
