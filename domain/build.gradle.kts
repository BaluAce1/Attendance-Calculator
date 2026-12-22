import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin/JVM module: domain models, calculator and repository interfaces.
// It has NO Android dependencies, so it is impossible for Android APIs to leak into domain logic.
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
    // Coroutines Flow only (repository contracts expose Flow). Pure JVM, no Android.
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
}
