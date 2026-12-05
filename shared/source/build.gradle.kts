plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
}

kotlin {
    jvmToolchain(21)
    androidTarget()
    jvm()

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
            api(libs.kotlinx.coroutines.core)
        }

        jvmSharedMain.dependencies {
            api(project(":shared:core"))
            api(project(":quickjs"))
            api(libs.nanohttpd)
            implementation(libs.okhttp)
            implementation(libs.okhttp.dnsoverhttps)
            implementation(libs.jsoup)
            implementation(libs.androidx.annotation)
            compileOnly(libs.org.json)
        }

        jvmSharedTest.dependencies {
            implementation(libs.junit)
            implementation(libs.org.json)
        }
    }
}

android {
    namespace = "com.github.avbox.shared.source"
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

configurations.configureEach {
    exclude(group = "xmlpull", module = "xmlpull")
    exclude(group = "xpp3", module = "xpp3_min")
}

dependencies {
    add("jvmTestImplementation", libs.org.json)
}
