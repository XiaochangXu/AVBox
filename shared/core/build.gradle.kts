plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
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

        jvmSharedMain.dependencies {
            api(libs.gson)
            api(libs.xstream)
            api(libs.androidx.room.runtime)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.kotlinx.coroutines.core)
            compileOnly(libs.org.json)
            implementation(libs.okhttp)
            implementation(libs.okhttp.dnsoverhttps)
            implementation(libs.coil.network.okhttp)
        }

        jvmSharedTest.dependencies {
            implementation(libs.junit)
        }
    }
}

android {
    namespace = "com.github.avbox.shared.core"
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

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    add("jvmTestImplementation", libs.org.json)
    add("kspJvm", libs.androidx.room.compiler)
    add("kspAndroid", libs.androidx.room.compiler)
}
