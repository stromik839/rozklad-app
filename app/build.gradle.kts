plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "rozklad.app.o"
    compileSdk = 35

    defaultConfig {
        applicationId = "rozklad.app.o"
        minSdk = 26
        targetSdk = 35
        // кожна збірка на GitHub має свій номер, що лише росте: телефон пропонує «оновити»
        val ciRun = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        versionCode = if (ciRun != null) 2000 + ciRun else 2000
        // для людей — просто «2.0»; у пробної версії ще й коміт, щоб знати, яка саме збірка
        versionName = "2.0"
    }

    signingConfigs {
        // Ключ підпису НІКОЛИ не лежить у репозиторії: CI бере його із секретів (ROZKLAD_KEYSTORE_B64).
        val store = System.getenv("ROZKLAD_KEYSTORE")
        if (!store.isNullOrBlank() && file(store).isFile) {
            create("private") {
                storeFile = file(store)
                storePassword = System.getenv("ROZKLAD_KEYSTORE_PASSWORD")
                keyAlias = "rozklad"
                keyPassword = System.getenv("ROZKLAD_KEYSTORE_PASSWORD")
                storeType = "pkcs12"
            }
        }
    }

    buildTypes {
        // «Проба» ставиться поруч зі справжнім (свій id, ключ debug), але зібрана як реліз:
        // з налагодженням Compose помітно гальмує при швидкому гортанні.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = System.getenv("GITHUB_SHA")?.take(7)?.let { "-$it" } ?: "-dev"
            resValue("string", "app_name", "Розклад 2 (проба)")
            isDebuggable = false
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("private") ?: signingConfigs.getByName("debug")
            resValue("string", "app_name", "Розклад")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }
    buildFeatures { compose = true }
    packaging {
        resources { excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*") }
    }
    lint {
        checkOnly += "NewApi"
        fatal += "NewApi"
        abortOnError = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.palette)
    implementation(libs.zxing.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
}
