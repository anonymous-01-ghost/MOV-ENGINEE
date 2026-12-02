plugins {
    id("org.jetbrains.kotlin.jvm")
}

group = "com.vmox.enginee"
version = "0.1.0"

kotlin {
    jvmToolchain(17)
}

tasks.test {
    useJUnitPlatform()
}

dependencies {
    testImplementation(kotlin("test"))
}
