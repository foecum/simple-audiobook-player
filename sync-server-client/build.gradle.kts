plugins {
    id("voice.kmp-module")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:sync"))
            implementation(project(":core:model"))
        }
    }
}
