plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    id("maven-publish")
}

group = rootProject.group
version = rootProject.version

kotlin {
    android {
        namespace = "com.vmox.enginee"
        compileSdk = 37
        minSdk = 23
    }

    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

publishing {
    publications.withType<MavenPublication>().configureEach {
        pom {
            name.set("MOV-ENGINEE")
            description.set("Independent Kotlin Multiplatform catalog integration library for VMOX PLAY.")
            url.set("https://github.com/anonymous-01-ghost/MOV-ENGINEE")
            scm {
                url.set("https://github.com/anonymous-01-ghost/MOV-ENGINEE")
                connection.set("scm:git:https://github.com/anonymous-01-ghost/MOV-ENGINEE.git")
                developerConnection.set("scm:git:ssh://git@github.com/anonymous-01-ghost/MOV-ENGINEE.git")
            }
        }
    }
    repositories {
        maven {
            name = "buildDirectory"
            url = uri(layout.buildDirectory.dir("repository"))
        }
    }
}
