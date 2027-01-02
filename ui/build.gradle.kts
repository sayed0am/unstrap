import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.detekt)
}

// What both phones show: the theme, the words, the shared parts and the view models for now, the screens later. It names
// no strap, and of ours it uses only :core.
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
        // The fonts (src/androidMain/res), and packing what both phones read (src/commonMain/composeResources).
        androidResources { enable = true }
    }
    iosArm64()
    iosSimulatorArm64()

    compilerOptions {
        allWarningsAsErrors.set(true)
        // PhoneLocale is each phone's own class.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":core"))
            api(libs.cmp.runtime)
            api(libs.cmp.foundation)
            api(libs.cmp.ui)
            api(libs.cmp.material3)
            api(libs.cmp.resources)
            api(libs.squircle.shape)
            api(libs.lifecycle.viewmodel)
            // Keeps the day picked while the phone closes the app in the background.
            api(libs.lifecycle.viewmodel.savedstate)
            // Screens stop listening while the app is in the background.
            api(libs.lifecycle.runtime.compose)
            api(libs.lifecycle.viewmodel.compose)
            // The blur under the sheets and the floating bar.
            api(libs.haze.blur)
        }
        androidMain.dependencies {
            // Android's back gesture.
            implementation(libs.activity.compose)
        }
        iosMain.dependencies {
            // The iPhone's swipe back.
            implementation(libs.navigationevent.compose)
        }
        // The sample screens' database (samples/), only in the simulator.
        iosSimulatorArm64Main.dependencies {
            implementation(libs.sqlite.bundled)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
    }
}

// As :app: what :core's classes promise Compose, and the reports of what it makes of them (build/compose_compiler).
composeCompiler {
    reportsDestination = layout.buildDirectory.dir("compose_compiler")
    metricsDestination = layout.buildDirectory.dir("compose_compiler")
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("config/compose-stability.conf"))
}

compose.resources {
    packageOfResClass = "org.openstrap.ui.words"
    // The screens still in :app read them too.
    publicResClass = true
    // The iPhone packs the same two font files that Android reads as its own resources.
    customDirectory("iosMain", provider { layout.projectDirectory.dir("src/androidMain/res") })
}

// Same rules as :app (config/detekt.yml). Old findings live in detekt-baseline-mainAndroid.xml, read by detektMainAndroid:
// what came from :app's baseline with the code that moved.
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt.yml"))
}

dependencies {
    detektPlugins(libs.compose.rules.detekt)
}

tasks.named<dev.detekt.gradle.Detekt>("detektMainAndroid") {
    baseline.set(file("detekt-baseline-mainAndroid.xml"))
    val compile = tasks.named("compileAndroidMain", org.jetbrains.kotlin.gradle.tasks.KotlinCompile::class.java)
    classpath.setFrom(compile.flatMap { it.destinationDirectory }, compile.map { it.libraries })
}
// The accessors Compose writes for the fonts and the words aren't ours to style, so detekt reads them compiled.
val generated = listOf("**/Res.kt", "**/*.*Main.kt", "**/*ResourceCollectors.kt")
tasks.withType<dev.detekt.gradle.Detekt>().configureEach { exclude(generated) }
tasks.withType<dev.detekt.gradle.DetektCreateBaselineTask>().configureEach { exclude(generated) }
