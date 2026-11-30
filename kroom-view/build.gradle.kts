@file:OptIn(ExperimentalKotlinGradlePluginApi::class)

import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

description = "Kroom view components - WebView integration for embedding kroom webapps"

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.multiplatform)
}


kotlin {
    applyDefaultHierarchyTemplate {
        common {
            group("commonJs") {
                withJs()
                withWasmJs()
            }
        }
    }
    jvmToolchain(21)
    targets.configureEach {
        compilations.configureEach {
            compileTaskProvider.get().compilerOptions {
                freeCompilerArgs.add("-Xexpect-actual-classes")
            }
        }
    }

    // JVM target (base for Android, also usable standalone)
    jvm {
        testRuns["test"].executionTask.configure {
            useJUnitPlatform()
        }
    }

    // Android JVM target; the layout and themes need resources, off by default on this plugin
    android {
        namespace = "com.republicate.kroom.view"
        compileSdk = 36
        minSdk = 24
        compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
        androidResources { enable = true }
        // ViewHandler logs through android.util.Log, a stub in host tests
        withHostTest { isReturnDefaultValues = true }
    }

    // JS targets
    js {
        browser {
            testTask {
                useKarma {
                    useChromeHeadless()
                }
            }
        }
        nodejs()
        compilations.all {
            compileTaskProvider.configure {
                compilerOptions.freeCompilerArgs.add("-Xir-minimized-member-names=false")
            }
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    // Apple targets (require macOS to build binaries, but klibs cross-compile)
    iosX64()
    iosArm64()
    iosSimulatorArm64()
    macosX64()
    macosArm64()

    // Other native targets (headless only, no WebView)
    linuxX64()
    linuxArm64()
    mingwX64()

    sourceSets {
        val commonMain by getting {
            dependencies {
                api(project(":kroom-common"))
                implementation(libs.kotlin.logging)
            }
        }
        val commonTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
            }
        }

        val jvmMain by getting {
            dependencies {
                implementation(libs.velocity.engine.core)
            }
        }

        val androidMain by getting {
            dependencies {
                implementation(libs.velocity.engine.core)
                implementation(libs.androidx.core)
                implementation(libs.androidx.appcompat)
                implementation(libs.androidx.webkit)
                implementation(libs.android.material)
            }
        }

        // by name: the accessor only exists once the host test is declared above
        getByName("androidHostTest").dependencies {
            runtimeOnly(libs.velocity.engine.scripting)   // its templates are interpreted
        }

        val jsMain by getting
        val wasmJsMain by getting

        // iOS targets with WKWebView support
        val iosMain by getting {
            // iosMain is created by default hierarchy template
            // It provides WKWebView-based implementation
        }

        // Other native targets remain headless (use nativeMain stub)
        val nativeMain by getting

        all {
            languageSettings.optIn("kotlin.ExperimentalStdlibApi")
        }
    }
}
