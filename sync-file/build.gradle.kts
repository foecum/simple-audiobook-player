plugins {
    id("sap.kmp-module")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:sync"))
            implementation(project(":core:model"))
        }
    }
}
