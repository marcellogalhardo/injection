import kotlinx.benchmark.gradle.JvmBenchmarkTarget
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinAllopen)
    alias(libs.plugins.kotlinxBenchmark)
}

allOpen {
    annotation("org.openjdk.jmh.annotations.State")
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }
    macosArm64()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.injectionCore)
            implementation(libs.kotlinx.benchmark.runtime)
        }
        jvmMain.dependencies {
            implementation("io.insert-koin:koin-core:4.0.4")
            implementation("org.kodein.di:kodein-di:7.25.0")
        }
    }
}

benchmark {
    configurations {
        named("main") {
            warmups = 3
            iterations = 5
            iterationTime = 500
            iterationTimeUnit = "ms"
            outputTimeUnit = "ns"
            mode = "avgt"
            exclude("comparison")
        }
        register("fast") {
            warmups = 1
            iterations = 2
            iterationTime = 200
            iterationTimeUnit = "ms"
            outputTimeUnit = "ns"
            mode = "avgt"
            exclude("comparison")
        }
        register("koin") {
            warmups = 2
            iterations = 3
            iterationTime = 300
            iterationTimeUnit = "ms"
            outputTimeUnit = "ns"
            mode = "avgt"
            include("KoinComparisonBenchmark")
            include("KoinScalingComparisonBenchmark")
            include("KoinDepthComparisonBenchmark")
        }
        register("kodein") {
            warmups = 2
            iterations = 3
            iterationTime = 300
            iterationTimeUnit = "ms"
            outputTimeUnit = "ns"
            mode = "avgt"
            include("KodeinComparisonBenchmark")
            include("KodeinScalingComparisonBenchmark")
            include("KodeinDepthComparisonBenchmark")
        }
        register("typeKey") {
            warmups = 2
            iterations = 3
            iterationTime = 300
            iterationTimeUnit = "ms"
            outputTimeUnit = "ns"
            mode = "avgt"
            include("TypeKeyComparisonBenchmark")
        }
    }
    targets {
        register("jvm") {
            this as JvmBenchmarkTarget
            jmhVersion = "1.37"
        }
        register("macosArm64")
    }
}
