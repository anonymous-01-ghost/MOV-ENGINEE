plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
}

group = providers.environmentVariable("GROUP")
    .map { "$it.MOV-ENGINEE" }
    .orElse("com.vmox.enginee")
    .get()

version = providers.environmentVariable("VERSION")
    .orElse(providers.gradleProperty("VERSION_NAME"))
    .orElse("0.1.0-SNAPSHOT")
    .get()
