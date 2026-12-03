plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.dave.futurepc"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dave.futurepc"
        minSdk = 26
        targetSdk = 35
        // CI передаёт номер сборки: у каждой сборки своя версия
        val build = (System.getenv("BUILD_NUMBER") ?: "0").toInt()
        versionCode = maxOf(1, build)
        versionName = System.getenv("APP_VERSION") ?: "2.$build"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Один постоянный ключ: новая версия ставится поверх старой и сохраняет сборку.
    signingConfigs {
        create("fixed") {
            storeFile = file("signing/futurepc.jks")
            storePassword = "futurepc"
            keyAlias = "futurepc"
            keyPassword = "futurepc"
        }
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("fixed") }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
        }
    }

    buildFeatures { compose = true }

    testOptions { unitTests.isReturnDefaultValues = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation(bom)
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("junit:junit:4.13.2")
}
