import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.detekt)
}

// One protocol for both phones: the JVM build goes into the Android app, the iOS builds into the iPhone app.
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
        // The module is small and clean, so a new warning fails the build here (audit section 10, step 5).
        allWarningsAsErrors.set(true)
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.coroutines.core)
            api(project(":core"))
            api(libs.datetime)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(project(":straps:testing"))
            implementation(project(":straps:pretend-helio"))
        }
        jvmTest.dependencies {
            implementation(libs.junit)
            // Only used to cross-check our B-163 implementation in tests, not shipped.
            implementation(libs.bouncycastle)
        }
    }
}

// Same rules as :app (config/detekt.yml). Old findings live in detekt-baseline-mainJvm.xml, read by detektMainJvm, the
// type resolved run over commonMain and jvmMain. detektAppleMainSourceSet covers the iPhone and Mac code and has no baseline.
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt.yml"))
}
tasks.withType<dev.detekt.gradle.Detekt>().configureEach {
    val own = file("detekt-baseline-${name.removePrefix("detekt").replaceFirstChar { it.lowercase() }}.xml")
    if (own.exists()) baseline.set(own)
}

dependencies {
    detektPlugins(libs.compose.rules.detekt)
}
