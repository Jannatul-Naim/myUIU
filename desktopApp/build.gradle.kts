import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
}

// Embedded Chromium (KCEF/JCEF) reaches into AWT internals.
val chromiumJvmArgs = listOf(
    "--add-opens", "java.desktop/sun.awt=ALL-UNNAMED",
    "--add-opens", "java.desktop/java.awt.peer=ALL-UNNAMED",
    "--add-opens", "java.desktop/sun.awt.X11=ALL-UNNAMED",
    "--add-opens", "java.desktop/sun.awt.windows=ALL-UNNAMED",
    "--add-opens", "java.desktop/sun.lwawt=ALL-UNNAMED",
    "--add-opens", "java.desktop/sun.lwawt.macosx=ALL-UNNAMED",
)

compose.desktop {
    application {
        mainClass = "com.myuiu.desktop.MainKt"
        jvmArgs += chromiumJvmArgs

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "myUIU"
            packageVersion = libs.versions.appVersionName.get()
            description = "UIU portals and study tools"
            vendor = "myUIU"
            // Modules the JVM runtime needs (networking, crypto, prefs, JNA).
            modules("java.net.http", "jdk.crypto.ec", "java.prefs", "jdk.unsupported", "java.naming")

            windows {
                menuGroup = "myUIU"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                // Fixed id so new versions upgrade the installed app instead of adding a second copy.
                upgradeUuid = "3f1d6c52-8a54-4c2e-9d37-5b6f0a9e7c21"
                iconFile.set(project.file("src/main/resources/icon.ico"))
            }
        }

        buildTypes.release.proguard {
            // R8/ProGuard on desktop needs extra rules for Chromium and Ktor; ship unshrunk.
            isEnabled.set(false)
        }
    }
}
