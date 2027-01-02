plugins {
    alias(libs.plugins.kotlin.multiplatform)
    // Packs the words, fonts and pictures of :ui into the app.
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.detekt)
}

// The iPhone app's Kotlin: Bluetooth, and what keeps the strap connected and synced. The Swift side is in App/. The Mac
// build is for the Bluetooth test app (bluetooth-test), which uses the same Bluetooth link.
kotlin {
    jvmToolchain(21)
    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            // Not "Unstrap": the app's own Swift module has that name.
            baseName = "UnstrapShared"
            isStatic = true
        }
    }
    macosArm64()

    compilerOptions {
        allWarningsAsErrors.set(true)
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":core"))
            implementation(project(":protocol"))
            implementation(libs.coroutines.core)
            // The Compose compiler asks for it in every target.
            implementation(libs.cmp.runtime)
        }
        // The simulator has no Bluetooth, so its build talks to a pretend strap. The build for an iPhone has none of it.
        iosSimulatorArm64Main.dependencies {
            implementation(project(":straps:pretend-helio"))
            // The screens with made up readings.
            implementation(project(":ui"))
        }
        iosSimulatorArm64Test.dependencies {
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
