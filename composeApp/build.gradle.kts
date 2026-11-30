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

val hostOs: org.gradle.internal.os.OperatingSystem =
    org.gradle.internal.os.OperatingSystem
        .current()

compose.desktop {
    application {
        mainClass = "sap.desktop.MainKt"
        // Lets the app name its window (see WindowClass), so the dock shows the right icon. The
        // X11 package exists only in Linux runtimes, so the option is for Linux only.
        if (hostOs.isLinux) jvmArgs("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED")
        nativeDistributions {
            // A package can only be built on the system it is for.
            when {
                hostOs.isLinux -> targetFormats(TargetFormat.Deb, TargetFormat.AppImage)
                hostOs.isMacOsX -> targetFormats(TargetFormat.Dmg)
                else -> targetFormats(TargetFormat.Msi)
            }
            packageName = "simple-audiobook-player"
            packageVersion = "0.1.1"
            description =
                "A local-first audiobook player with position memory and optional folder sync"
            vendor = "Fauz Ecum"
            copyright = "Copyright (c) 2026 Fauz Ecum"
            licenseFile.set(rootProject.file("LICENSE"))
            // The runtime image holds only what the app needs; see `suggestRuntimeModules`.
            modules("java.instrument", "java.prefs", "java.sql", "jdk.unsupported")
            linux {
                iconFile.set(project.file("../packaging/icons/simple-audiobook-player-512.png"))
                debMaintainer = "foecum@gmail.com"
                appCategory = "sound"
                menuGroup = "Audio"
                shortcut = true
            }
            macOS {
                iconFile.set(project.file("../packaging/icons/simple-audiobook-player.icns"))
                bundleID = "io.github.foecum.simpleaudiobookplayer"
                dockName = "Simple Audiobook Player"
                // macOS packages need a version that starts at 1 or higher.
                dmgPackageVersion = "1.0.1"
            }
            windows {
                iconFile.set(project.file("../packaging/icons/simple-audiobook-player.ico"))
                menuGroup = "Simple Audiobook Player"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "87f9ad51-6ff4-4f48-9ca7-25071ee6dc67"
            }
        }
    }
}

// jpackage writes the .deb's menu entry from a bare template (lower-case name, one invalid
// category, no keywords). After packaging, the .deb is unpacked, our entry (packaging/*.desktop,
// with the paths of the installed app) put in its place, and the .deb packed again.
val installDir = "/opt/simple-audiobook-player"
val menuEntry = "$installDir/lib/simple-audiobook-player-simple-audiobook-player.desktop"

fun run(vararg command: String) {
    val process = ProcessBuilder(*command).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().readText()
    check(process.waitFor() == 0) { "${command.joinToString(" ")} failed:\n$output" }
}

tasks
    .withType<org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask>()
    .matching { it.name == "packageDeb" || it.name == "packageReleaseDeb" }
    .configureEach {
        // LibVLC plays the audio; it comes from the system (see README), so the package asks for it.
        freeArgs.addAll("--linux-package-deps", "\"libvlc5, vlc-plugin-base\"")
        val entry = rootProject.file("packaging/simple-audiobook-player.desktop")
        val work =
            layout.buildDirectory
                .dir("deb-repack")
                .get()
                .asFile
        doLast {
            val deb =
                destinationDir
                    .get()
                    .asFile
                    .walk()
                    .single { it.name.endsWith(".deb") }
            work.deleteRecursively()
            run("dpkg-deb", "-R", deb.path, work.path)
            val text =
                entry.readLines().joinToString("\n", postfix = "\n") { line ->
                    when {
                        line.startsWith("Exec=") -> "Exec=$installDir/bin/simple-audiobook-player"
                        line.startsWith(
                            "Icon=",
                        ) -> "Icon=$installDir/lib/simple-audiobook-player.png"
                        else -> line
                    }
                }
            File(work, menuEntry).writeText(text)
            run("dpkg-deb", "--root-owner-group", "--build", work.path, deb.path)
            work.deleteRecursively()
        }
    }

// ---- AppImage -------------------------------------------------------------------------------
// `packageAppImage` (jpackage's "app-image") makes a plain folder, not a .AppImage file. The two
// tasks below turn that folder into an AppDir (AppRun, menu entry, icon) and wrap it with
// `appimagetool`, which is not a project dependency: download it from
// https://github.com/AppImage/appimagetool/releases and put it on the PATH.
val appDir = layout.buildDirectory.dir("appimage/SimpleAudiobookPlayer.AppDir")

val assembleAppDir =
    tasks.register<Sync>("assembleAppDir") {
        dependsOn("packageAppImage")
        into(appDir)
        from(layout.buildDirectory.dir("compose/binaries/main/app/simple-audiobook-player")) {
            into("opt/simple-audiobook-player")
        }
        from(rootProject.file("packaging/simple-audiobook-player.desktop"))
        from(rootProject.file("packaging/icons/simple-audiobook-player-512.png")) {
            rename { "simple-audiobook-player.png" }
        }
        from(rootProject.file("packaging/AppRun"))
    }

tasks.register<Exec>("packageAppImageFile") {
    group = "compose desktop"
    description = "Builds SimpleAudiobookPlayer-<version>-x86_64.AppImage (needs appimagetool)"
    dependsOn(assembleAppDir)
    val version = compose.desktop.application.nativeDistributions.packageVersion
    val output =
        layout.buildDirectory.file(
            "appimage/SimpleAudiobookPlayer-$version-x86_64.AppImage",
        )
    environment("ARCH", "x86_64")
    environment("APPIMAGE_EXTRACT_AND_RUN", "1") // so it also works where FUSE is unavailable
    commandLine("appimagetool", appDir.get().asFile.path, output.get().asFile.path)
    doFirst {
        val found = ProcessBuilder("which", "appimagetool").start().waitFor() == 0
        check(found) {
            "appimagetool is not on the PATH. Download it from " +
                "https://github.com/AppImage/appimagetool/releases, make it executable and retry."
        }
    }
}
