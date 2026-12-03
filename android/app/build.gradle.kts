plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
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
        versionName = System.getenv("APP_VERSION") ?: "1.$build"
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

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    // Интерфейс — тот же, что и у веб-версии: папка web/ в корне репозитория
    sourceSets.getByName("main") {
        assets.srcDir("../../web")
    }
}

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("junit:junit:4.13.2")
}
