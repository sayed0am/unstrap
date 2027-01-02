import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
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

    // databaseTest: tests that open the database with the SQLite an iPhone gets. Android's are in :app, with its own.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("database") {
                withJvm()
                group("native")
            }
        }
    }

    compilerOptions {
        allWarningsAsErrors.set(true)
        // Room writes the actual side of an expect object (OpenStrapDatabaseConstructor), which Kotlin still calls beta.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.coroutines.core)
            api(libs.datetime)
            // The database (db/). Each phone opens it with its own SQLite.
            api(libs.room.runtime)
            // The settings (settings/). Each phone opens its own file.
            api(libs.datastore.preferences.core)
            // What a backup is written to and read from (backup/).
            api(libs.okio)
            implementation(libs.serialization.json)
        }
        // Java's zip, for Android and the JVM. Two targets can't share a source set that uses Java, so each compiles it.
        listOf(androidMain, jvmMain).forEach { it.configure { kotlin.srcDir("src/javaMain/kotlin") } }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
        named("databaseTest") {
            dependencies { implementation(libs.sqlite.bundled) }
        }
        jvmTest.dependencies {
            implementation(libs.room.testing)
        }
    }
}

// Same rules as :app (config/detekt.yml). Old findings live in detekt-baseline-mainJvm.xml, read by detektMainJvm: what
// came from :app's baseline with the code that moved.
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt.yml"))
}
// Not the code Room generates.
tasks.withType<dev.detekt.gradle.Detekt>().configureEach { exclude { "/build/generated/" in it.file.invariantSeparatorsPath } }
tasks.named<dev.detekt.gradle.Detekt>("detektMainJvm") { baseline.set(file("detekt-baseline-mainJvm.xml")) }

// Room's exported schemas, one per version. They are how every old version still updates, so they never change.
room { schemaDirectory("$projectDir/schemas") }

dependencies {
    listOf("kspAndroid", "kspJvm", "kspIosArm64", "kspIosSimulatorArm64", "kspMacosArm64").forEach { add(it, libs.room.compiler) }
    detektPlugins(libs.compose.rules.detekt)
}
