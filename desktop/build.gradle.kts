import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.jetbrains.compose.desktop.application.dsl.AotMode
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

val desktopJdk = 25

kotlin {
    jvmToolchain(desktopJdk)
}

val desktopJavaHome = javaToolchains.launcherFor {
    languageVersion = JavaLanguageVersion.of(desktopJdk)
}.map { it.metadata.installationPath.asFile.absolutePath }

version = providers.gradleProperty("avboxVersion").getOrElse("1.3.2")

val javafxPlatform = run {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    when {
        os.contains("win") -> "win"
        os.contains("mac") -> if (System.getProperty("os.arch") == "aarch64") "mac-aarch64" else "mac"
        else -> "linux"
    }
}

val javafxVersion = "21.0.5"
dependencies {
    implementation(project(":shared:core"))
    implementation(project(":shared:source"))
    implementation(project(":shared:ui"))
    implementation(project(":quickjs"))
    compileOnly(libs.org.json)
    runtimeOnly(libs.android.json)
    testCompileOnly(libs.org.json)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.coil.network.okhttp)
    implementation(libs.jna)
    implementation(libs.bcprov.jdk18on)
    implementation("org.openjfx:javafx-base:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-graphics:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-controls:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-media:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-web:$javafxVersion:$javafxPlatform")
    implementation("org.openjfx:javafx-swing:$javafxVersion:$javafxPlatform")
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    testImplementation(libs.junit)
    testImplementation(compose.desktop.uiTestJUnit4)
}

configurations.configureEach {
    exclude(group = "org.jetbrains.compose.runtime", module = "runtime-desktop")
}

tasks.processResources {
    val v = project.version.toString()
    filesMatching("avbox-version.properties") {
        expand("version" to v)
    }
}

val cleanTryRunLibs by tasks.registering(Delete::class) {
    delete(layout.buildDirectory.dir("try-run/libs"))
}

val nodeRuntimeExecutable = rootProject.layout.projectDirectory.file("desktop/runtime/node/node.exe")

val verifyNodeRuntime by tasks.registering {
    inputs.file(nodeRuntimeExecutable)
    doLast { }
}

val collectTryRun by tasks.registering(Copy::class) {
    dependsOn(tasks.named("jar"))
    dependsOn(cleanTryRunLibs)
    dependsOn(verifyNodeRuntime)
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    into(layout.buildDirectory.dir("try-run"))
    from(configurations.named("runtimeClasspath")) { into("libs") }
    from(tasks.named("jar")) { into("libs") }
    from(rootProject.file("desktop/runtime/mpv")) {
        include("*.dll")
        into("runtime/mpv")
    }
    from(rootProject.file("desktop/runtime/node")) {
        include("node.exe")
        into("runtime/node")
    }
    from(rootProject.file("desktop/runtime/quickjs")) {
        include("quickjs-android-wrapper.dll")
        into("runtime/quickjs")
    }
    from(rootProject.file("desktop/launcher")) {
        include("AVBox.bat", "AVBox.ico", "*.vbs")
        into("")
    }
}

val desktopRelease = providers.gradleProperty("avboxDesktopRelease")
    .map { it.toBoolean() }
    .orElse(false)

compose.desktop {
    application {
        mainClass = "com.github.avbox.desktop.MainKt"
        javaHome = desktopJavaHome.get()
        if (desktopRelease.get()) {
            jvmArgs += "-Davbox.desktop.debug=false"
        }
        buildTypes.release {
            proguard.isEnabled.set(false)
            aot {
                mode = AotMode.AotPrebuild
            }
        }
        nativeDistributions {
            packageName = "AVBox"
            packageVersion = providers.gradleProperty("desktopVersion")
                .orElse(providers.gradleProperty("avboxVersion"))
                .getOrElse("1.3.2")
            description = "AVBox Desktop"
            vendor = "AVBox"
            targetFormats(TargetFormat.AppImage)
            modules(
                "jdk.httpserver", "jdk.unsupported", "jdk.unsupported.desktop",
                "java.management", "jdk.management",
                "java.naming", "java.sql", "jdk.charsets",
                "java.net.http", "jdk.jsobject", "jdk.xml.dom",
                "jdk.localedata",
            )
            windows {
                iconFile.set(project.file("launcher/AVBox.ico"))
            }
            val altDir = project.findProperty("desktopDistDir") as String?
            if (!altDir.isNullOrEmpty()) {
                outputBaseDir.set(rootProject.file(altDir))
            }
        }
    }
}
