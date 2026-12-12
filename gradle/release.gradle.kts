// Aggregate release entry point, kept separate from the loader scripts.
val publishAll = tasks.register("publishAllVersions") {
    group = "publishing"
    description = "Publish all supported loaders to CurseForge."
}
subprojects {
    val node = this
    publishAll.configure { dependsOn(node.path + ":publishMods") }
    tasks.matching { it.name == "publishCurseforge" }.configureEach {
        mustRunAfter(rootProject.subprojects.filter { it.path < node.path }.map { it.path + ":publishCurseforge" })
    }
}
