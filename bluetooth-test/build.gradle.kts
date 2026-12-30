plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.detekt)
}

// A Mac app that tries the shared strap code on a real strap before the iPhone app exists (build.sh). It builds for the
// iPhone too, and uses that app's Bluetooth link.
kotlin {
    jvmToolchain(21)
    macosArm64 {
        binaries.framework {
            baseName = "StrapTest"
            isStatic = true
        }
    }
    iosArm64()
    iosSimulatorArm64()

    compilerOptions {
        allWarningsAsErrors.set(true)
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(project(":protocol"))
            implementation(project(":iphone"))
            implementation(libs.coroutines.core)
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
