plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(25)
    androidTarget()
    jvm()

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
        freeCompilerArgs.add("-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
    }

    sourceSets {
        val jvmSharedMain by creating {
            dependsOn(commonMain.get())
        }
        val jvmSharedTest by creating {
            dependsOn(commonTest.get())
        }
        androidMain.get().dependsOn(jvmSharedMain)
        jvmMain.get().dependsOn(jvmSharedMain)
        androidUnitTest.get().dependsOn(jvmSharedTest)
        jvmTest.get().dependsOn(jvmSharedTest)

        commonMain.dependencies {
            api(compose.runtime)
            api(compose.foundation)
            api(compose.ui)
            api(compose.material3)
            api(libs.materialkolor)
            api(compose.materialIconsExtended)
            implementation(libs.compose.material.ripple)
            api(compose.components.resources)
        }

        androidMain.dependencies {
            implementation(project.dependencies.platform(libs.androidx.compose.bom))
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.compose.material3)
            implementation(libs.capsule)
            implementation(project(":libs:coui"))
            implementation(project(":libs:coui-material3"))
            implementation(project(":libs:coui-icons"))
        }

        jvmSharedMain.dependencies {
            api(project(":shared:core"))
            api(libs.coil.core)
            api(libs.coil.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.okhttp)
        }

        jvmMain.dependencies {
            implementation(libs.jetbrains.compose.material3)
            implementation(libs.kyant.shapes)
        }

        jvmSharedTest.dependencies {
            implementation(libs.junit)
        }
    }
}

android {
    namespace = "com.github.avbox.shared.ui"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }

}

androidComponents {
    onVariants { variant ->
        variant.sources.res?.addStaticSourceDirectory("src/commonMain/composeResources")
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.github.avbox.shared.ui.resources"
}

configurations.configureEach {
    exclude(group = "xmlpull", module = "xmlpull")
    exclude(group = "xpp3", module = "xpp3_min")
}
