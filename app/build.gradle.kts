import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
}

android {
    namespace = "br.luan.scancam"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()
    compileSdkMinor =
        libs.versions.compileSdkMinor
            .get()
            .toInt()

    defaultConfig {
        applicationId = "br.luan.scancam"
        minSdk = 30
        targetSdk = 36
        versionCode = 13
        versionName = "0.8.2"
        // O reconhecedor de texto traz código nativo: só o dos celulares, para o app não crescer à toa.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // Chave fixa das versões publicadas, vinda do ambiente (docs/assinatura-apk.md).
    val storeFromEnv = System.getenv("SIGNING_STORE_FILE")
    signingConfigs {
        create("teste") {
            storeFile = rootProject.file("familia/chave-de-teste/chave-teste.jks")
            storePassword = "***"
            keyAlias = "t"
            keyPassword = "***"
        }
        if (storeFromEnv != null) {
            create("release") {
                storeFile = file(storeFromEnv)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Igual à publicada, mas instala ao lado dela, com identificador e chave de teste (docs/adr/familia/0008).
        create("previa") {
            initWith(getByName("release"))
            applicationIdSuffix = ".teste"
            signingConfig = signingConfigs.getByName("teste")
            matchingFallbacks += "release"
        }
    }

    // As telas são abertas e fotografadas nos testes (app/build/screenshots).
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":familia"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(project(":visao"))
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.mlkit.text.recognition)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
