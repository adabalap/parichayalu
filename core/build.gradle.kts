plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Plain Kotlin with no Android and no third-party code, so every rule in here can be tested in seconds.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

dependencies {
    testImplementation(libs.junit)
}
