plugins {
    id("sap.kmp-module")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:model"))
            implementation(project(":core:database"))
        }
    }
}
