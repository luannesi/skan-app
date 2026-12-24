import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Detecção de bordas, filtros e PDF. Não depende do Android, então os testes rodam em qualquer computador.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit4)
}
