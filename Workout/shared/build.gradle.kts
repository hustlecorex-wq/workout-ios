import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.ksp)
}

kotlin {
    // A desktop window on the JVM. Not shipped anywhere: it exists so the common code
    // compiles, the tests run and the screens can be looked at on a PC without Xcode.
    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    // iPhone and the Apple Silicon simulator. No iosX64: the Xcode project builds the
    // simulator for arm64 only (ARCHS in iosApp/project.yml), and CI runs on Apple Silicon.
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            // Static: nothing to embed or sign separately inside the .app, and Room's
            // bundled SQLite links straight into the app binary.
            isStatic = true
            binaryOption("bundleId", "com.hustlecorex.workout.shared")
        }
    }

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
        optIn.addAll(
            "kotlin.time.ExperimentalTime",
            "kotlin.concurrent.atomics.ExperimentalAtomicApi",
            "kotlin.io.encoding.ExperimentalEncodingApi",
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.ui.ExperimentalComposeUiApi",
        )
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(libs.compose.backhandler)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.atomicfu)
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
            implementation(libs.ktor.client.core)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.ktor.client.java)
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(libs.junit)
                implementation(kotlin("test-junit"))
            }
        }
    }
}

// Room's annotation processor runs once per target and writes that target's
// WorkoutDatabaseConstructor actual. The iOS ones run on the Mac during the Xcode build.
dependencies {
    add("kspDesktop", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
}

compose.resources {
    packageOfResClass = "com.hustlecorex.workout.resources"
    publicResClass = false
    generateResClass = always
}

compose.desktop {
    application {
        mainClass = "com.hustlecorex.workout.MainKt"
    }
}
