import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

// Tests play the real shipped levels rather than copies of them.
val levelsDir = rootProject.layout.projectDirectory.dir("app/src/main/assets/levels")

tasks.test {
    inputs.dir(levelsDir)
    systemProperty("levels.dir", levelsDir.asFile.path)
}

dependencies {
    implementation(libs.jbox2d)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
