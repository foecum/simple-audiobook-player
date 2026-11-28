import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("voice.kmp-module")
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:model"))
            implementation(project(":core:database"))
            implementation(project(":core:playback"))
            implementation(project(":core:library"))
            implementation(project(":core:sync"))
            implementation(project(":sync-file"))
            implementation(project(":sync-server-client"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }
    }
}

compose.desktop {
    application {
        mainClass = "voice.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.AppImage)
            packageName = "voice-desktop"
            packageVersion = "0.1.0"
        }
    }
}
