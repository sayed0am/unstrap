import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.library)
    alias(libs.plugins.detekt)
}

// What every strap and both phones share. It names no strap and no phone, and uses no other module of ours.
kotlin {
    jvmToolchain(21)
    jvm {
        // Bytecode level matches the Android app module.
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    // For the Android app. The database needs it: Room's Android build isn't its plain JVM one, which the tests and
    // :protocol use.
    android {
        namespace = "org.openstrap.core"
        // As :app.
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 30
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        withHostTest {}
    }
    iosArm64()
    iosSimulatorArm64()
    // For the Bluetooth test app (bluetooth-test), which runs on a Mac.
    macosArm64()

    compilerOptions {
        allWarningsAsErrors.set(true)
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.coroutines.core)
            api(libs.datetime)
            // The annotations on the database's rows and queries (db/). The database itself is still in :app.
            api(libs.room.common)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Same rules as :app (config/detekt.yml). Old findings live in detekt-baseline-mainJvm.xml, read by detektMainJvm: the
// long queries, which came from :app's baseline with them.
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt.yml"))
}
tasks.named<dev.detekt.gradle.Detekt>("detektMainJvm") { baseline.set(file("detekt-baseline-mainJvm.xml")) }

dependencies {
    detektPlugins(libs.compose.rules.detekt)
}
