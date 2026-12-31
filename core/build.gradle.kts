import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.detekt)
}

// What every strap and both phones share. It names no strap and no phone, and uses no other module of ours.
kotlin {
    jvmToolchain(21)
    jvm {
        // Bytecode level matches the Android app module.
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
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
            // The annotations on the database's row types (db/Entities.kt). The database itself is still in :app.
            api(libs.room.common)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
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
