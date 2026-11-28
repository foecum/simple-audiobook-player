plugins {
    // Declared here so every subproject shares one plugin classloader (fixes `clean`).
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.sqldelight) apply false
}

// Root aggregate: `./gradlew check` runs tests, ktlint and detekt in every module.
tasks.register("check") {
    group = "verification"
    description = "Runs check in all leaf modules."
    dependsOn(subprojects.filter { it.childProjects.isEmpty() }.map { "${it.path}:check" })
}
