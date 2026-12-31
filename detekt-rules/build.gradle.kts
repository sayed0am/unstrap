plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Our own detekt rules, which :app's detekt run loads. Nothing here ships in either app.
kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    compileOnly(libs.detekt.api)
    testImplementation(libs.detekt.api)
    testImplementation(libs.detekt.test)
    testImplementation(libs.detekt.test.utils)
    testImplementation(libs.junit)
    // The dates the tests' snippets compare.
    testImplementation(libs.datetime)
}

tasks.test {
    // A snippet that doesn't compile fails its test, so none passes for the wrong reason.
    systemProperty("compile-test-snippets", "true")
}
