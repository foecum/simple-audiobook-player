// Root aggregate: `./gradlew check` runs tests, ktlint and detekt in every module.
tasks.register("check") {
    group = "verification"
    description = "Runs check in all leaf modules."
    dependsOn(subprojects.filter { it.childProjects.isEmpty() }.map { "${it.path}:check" })
}
