plugins {
    id("me.modmuss50.mod-publish-plugin") version "2.1.1"
    id("dev.isxander.modstitch.base") version "0.8.5"
}

fun prop(name: String) = project.property(name).toString()
val mcVersion = prop("deps.minecraft")
val modId = prop("mod.id")
val nodeName = stonecutter.current.project
val loader = nodeName.substringAfterLast('-')
val targetJavaVersion = prop("deps.java").toInt()
val artifactVersion = "${prop("mod.version")}+$mcVersion"
group = prop("mod.group")
version = artifactVersion
base.archivesName = "$modId-$loader"

// Use the node's datagen directory in place in dev. Only Java needs preprocessing.
val generatedResources = file("src/generated/resources")
val generated: SourceSet = sourceSets.create("generated") {
    java.setSrcDirs(emptyList<File>())
    resources.setSrcDirs(emptyList<File>())
    output.setResourcesDir(generatedResources)
}
val stonecutterResources = layout.buildDirectory.dir("generated/stonecutter/main/resources").get().asFile
sourceSets.main {
    resources.setSrcDirs(resources.srcDirs.map { if (it == stonecutterResources) rootProject.file("src/main/resources") else it })
}
tasks.named<Sync>("stonecutterGenerate") { exclude("resources/**") }

val targetNeoForgeVersion = prop("deps.neoforge")
sourceSets.test {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().runtimeClasspath
}

modstitch {
    minecraftVersion = mcVersion
    javaVersion = targetJavaVersion

    metadata {
        modId = prop("mod.id")
        modName = prop("mod.name")
        modVersion = artifactVersion
        modGroup = prop("mod.group")
        modAuthor = prop("mod.authors")
        modDescription = prop("mod.description")
        modLicense = prop("mod.license")
    }

    moddevgradle {
        neoForgeVersion = targetNeoForgeVersion
        defaultRuns()

        configureNeoForge {
            // The mod is the main classes and resources and the datagen folder, read where it lies.
            mods.configureEach { sourceSet(generated) }
            runs {
                register("data") {
                    data()
                    ideName = "Minecraft Data ($nodeName)"
                    programArguments.addAll(
                        "--mod", modId, "--all",
                        "--output", generatedResources.absolutePath,
                        "--existing", layout.buildDirectory.dir("resources/main").get().asFile.absolutePath,
                    )
                }
                configureEach {
                    gameDirectory = rootProject.file("run/$nodeName")
                    systemProperty("forge.logging.markers", "REGISTRIES")
                    systemProperty("neoforge.enabledGameTestNamespaces", modId)
                }
            }
        }
    }
}

apply(from = rootProject.file("gradle/tacz.gradle.kts"))

java {
    withSourcesJar()
    toolchain.languageVersion = JavaLanguageVersion.of(targetJavaVersion)
}

tasks {
    withType<dev.isxander.modstitch.base.AppendModMetadataTask>().configureEach {
        onlyIf { mixins.get().isNotEmpty() || classTweakers.get().isNotEmpty() }
    }
    test { useJUnitPlatform() }
    named("processGeneratedResources") { enabled = false }
    withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
    processResources {
        val props = listOf("id", "name", "authors", "description", "license").associateWith { prop("mod.$it") } +
            listOf("loaderRange", "loaderDepRange", "minecraftRange", "taczRange", "packFormat").associateWith { prop("vers.$it") } +
            ("version" to artifactVersion)
        inputs.properties(props)
        filesMatching(listOf("META-INF/neoforge.mods.toml", "pack.mcmeta")) { expand(props) }
        exclude("META-INF/mods.toml")
    }
    withType<Jar>().configureEach { archiveVersion = artifactVersion }
    jar {
        from(generatedResources) { exclude(".cache/**") }
        manifest.attributes("Implementation-Version" to artifactVersion)
    }
}

publishMods {
    file = tasks.jar.flatMap { it.archiveFile }
    version = project.version.toString() // e.g. 0.1.0+1.20.1
    displayName = "${property("mod.name")} ${property("mod.version")} - MC $mcVersion ($loader)"
    modLoaders.add(loader)
    type = STABLE

    // Exercise the whole flow without uploading: -Ppublish.dryRun=true
    dryRun = providers.gradleProperty("publish.dryRun").map { it.toBoolean() }.orElse(false)

    changelog = providers.environmentVariable("CHANGELOG")
        .orElse(providers.provider { rootProject.file("CHANGELOG.md").takeIf { it.exists() }?.readText() })
        .orElse("See the project page.")

    curseforge {
        projectId = providers.gradleProperty("curseforge.projectId")
        accessToken = providers.environmentVariable("CURSEFORGE_TOKEN")
            .orElse(providers.gradleProperty("curseforge.token"))
        minecraftVersions.add(mcVersion)
        javaVersions.add(JavaVersion.toVersion(targetJavaVersion))
        // TacZ add-on: needed on both client and server (the plugin requires at least one).
        client = true
        server = true
    }
}
