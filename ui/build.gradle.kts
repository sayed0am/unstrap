import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.detekt)
}

// What both phones show: the view models for now, the screens later. It names no strap and no phone, and of ours it uses
// only :core.
kotlin {
    jvmToolchain(21)
    android {
        namespace = "org.openstrap.ui"
        // As :app.
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 30
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        // Android's log does nothing in these tests, instead of failing them.
        withHostTest { isReturnDefaultValues = true }
    }
    iosArm64()
    iosSimulatorArm64()

    compilerOptions {
        allWarningsAsErrors.set(true)
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":core"))
            api(libs.cmp.runtime)
            api(libs.cmp.foundation)
            api(libs.cmp.ui)
            api(libs.cmp.material3)
            api(libs.lifecycle.viewmodel)
            // Keeps the day picked while the phone closes the app in the background.
            api(libs.lifecycle.viewmodel.savedstate)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
    }
}

// Same rules as :app (config/detekt.yml).
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt.yml"))
}

dependencies {
    detektPlugins(libs.compose.rules.detekt)
}
