import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.vanniktechMavenPublish)
}

kotlin {
    explicitApi()

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    android {
        namespace = "dev.marcellogalhardo.injection.compose"
        compileSdk = 37
        minSdk = 21

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    iosArm64()
    iosSimulatorArm64()
    macosArm64()

    js {
        browser()
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    compilerOptions {
        allWarningsAsErrors.set(true)
        freeCompilerArgs.add("-Xreturn-value-checker=full")
        freeCompilerArgs.add("-Xname-based-destructuring=complete")
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.injectionCore)
            implementation(libs.compose.runtime)
            implementation(libs.compose.runtime.retain)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmTest.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    if (findProperty("signingInMemoryKeyId") != null || System.getenv("ORG_GRADLE_PROJECT_signingInMemoryKeyId") != null) {
        signAllPublications()
    }
    pom {
        name.set("injection-compose")
        description.set("Compose Multiplatform bindings providing LocalServiceProvider, rememberServiceScope, and retainServiceScope for injection-core.")
    }
}
