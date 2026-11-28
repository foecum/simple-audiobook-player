import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("sap.kmp-module")
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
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
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.napier)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.koin.core)
            implementation(libs.kotlinx.serialization.json)
        }
        jvmTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.compose.ui.test)
            implementation(libs.jaudiotagger)
        }
    }
}

compose.desktop {
    application {
        mainClass = "sap.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.AppImage)
            packageName = "simple-audiobook-player"
            packageVersion = "0.1.0"
        }
    }
}
