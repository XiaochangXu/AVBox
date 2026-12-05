// 本地 fork 自 io.github.kyant0:backdrop 2.0.1(Apache-2.0,见 NOTICE),
// 目的:高光/阴影/内阴影层"参数未变跳过 record"等内部性能优化 + HighlightStyle.Ambient 加 angle 参数
// + AmbientHighlightShaderString 背光侧改全透明;上游升级需手工合并。
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(21)
    androidTarget()
    jvm()

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            api(compose.runtime)
            api(compose.foundation)
            api(compose.ui)
            api(libs.kyant.shapes)
            implementation(libs.androidx.annotation)
            compileOnly(libs.jetbrains.annotations)
        }
    }
}

android {
    namespace = "com.kyant.backdrop"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}
