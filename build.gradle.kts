plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

group = "ie.setu"
version = "1.0.0"

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

kotlin {
    jvmToolchain(21)
}

application {
    applicationName = "expenses"
    mainClass = "ie.setu.expenses.MainKt"
}

tasks.test {
    useJUnitPlatform()
}