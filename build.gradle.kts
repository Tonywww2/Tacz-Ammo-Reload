import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

plugins {
    id("me.modmuss50.mod-publish-plugin") version "2.1.1"
    id("dev.architectury.loom") version "1.11.458"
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

val isGameRun = gradle.startParameter.taskNames.any { it.substringAfterLast(':') in setOf("runClient", "runServer") }
fun selection(key: String) = providers.gradleProperty(key).orNull.orEmpty()
    .split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
val excluded = selection("tcaWithout")
fun enabled(name: String) = "all" !in excluded && name !in excluded
val withArcana = isGameRun && enabled("arcana") && (
    selection("tcaWith").any { it == "all" || it == "arcana" } ||
        providers.gradleProperty("withArcana").orNull?.let { it.isBlank() || it.toBoolean() } == true
)
loom {
    silentMojangMappingsLicense()
    mods {
        create(modId) {
            sourceSet(sourceSets.main.get())
            sourceSet(generated)
        }
    }
    mixin { defaultRefmapName = "$modId.refmap.json" }
    forge { mixinConfig("$modId.mixins.json") }
    runs {
        create("data") {
            data()
            programArgs("--mod", modId, "--all", "--output", generatedResources.absolutePath,
                "--existing", layout.buildDirectory.dir("resources/main").get().asFile.absolutePath)
        }
        configureEach {
            runDir("../../run/$nodeName")
            ideConfigGenerated(stonecutter.current.isActive)
        }
    }
}

repositories {
    mavenCentral()
    maven("https://maven.neoforged.net/releases/")
    maven("https://maven.minecraftforge.net/")
    // Architectury API（KubeJS 的必需前置）——官方 maven，版本定位比 CurseForge 更直接
    maven("https://maven.architectury.dev/") {
        name = "Architectury"
        content { includeGroup("dev.architectury") }
    }
    // Modrinth（JEI/Oculus/Embeddium 等开发期测试 mod；用版本字符串定位，比 CurseForge fileId 稳定）
    maven("https://api.modrinth.com/maven") {
        name = "Modrinth"
        content { includeGroup("maven.modrinth") }
    }
}

val arcanaRuntimeInput = if (withArcana) {
    configurations.create("arcanaRuntimeInput") {
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
    }
} else {
    null
}
val extractedArcanaRuntime = arcanaRuntimeInput?.let { input ->
    val extractInner = tasks.register<Sync>("extractArcanaInner") {
        from({ zipTree(input.singleFile) }) {
            include("META-INF/mod.jar")
            eachFile { path = "mod.jar" }
            includeEmptyDirs = false
        }
        into(layout.buildDirectory.dir("arcana/input"))
    }
    files(layout.buildDirectory.file("arcana/input/mod.jar")).builtBy(extractInner)
}
val preparedArcanaLibraries = extractedArcanaRuntime?.let { runtime ->
    tasks.register<Zip>("prepareArcanaLibraries") {
        dependsOn(runtime)
        from({ zipTree(runtime.singleFile) }) {
            include("META-INF/jarjar/**")
        }
        from(rootProject.file("gradle/arcana-libraries.mods.toml")) {
            into("META-INF")
            rename { "mods.toml" }
        }
        from(rootProject.file("gradle/arcana-libraries.pack.mcmeta")) {
            rename { "pack.mcmeta" }
        }
        archiveFileName.set("arcana-libraries.jar")
        destinationDirectory.set(layout.buildDirectory.dir("arcana/runtime"))
    }
}
val preparedArcanaBootstrap = arcanaRuntimeInput?.let { input ->
    tasks.register<Zip>("prepareArcanaBootstrap") {
        from({ zipTree(input.singleFile) }) {
            include("group/taczexpands/coremod/**")
            include("META-INF/services/cpw.mods.modlauncher.api.ITransformationService")
        }
        archiveFileName.set("arcana-bootstrap.jar")
        destinationDirectory.set(layout.buildDirectory.dir("arcana/runtime"))
    }
}
val patchArcanaRemappedInvoker = if (withArcana) {
    tasks.register("patchArcanaRemappedInvoker") {
        doLast {
            val keyMappingAccessor = "group/taczexpands/client/mixin/accessor/IAccessorKeyMapping"
            val cameraAccessor = "group/taczexpands/client/mixin/accessor/IAccessorCamera"
            val entityRendererAccessor = "group/taczexpands/client/mixin/accessor/IAccessorEntityRenderer"
            val blockRayTraceAccessor = "group/taczexpands/server/mixin/accessor/IAccessorBlockRayTrace"
            val invokerRenames = mapOf(
                Triple(keyMappingAccessor, "release", "()V") to "invokeRelease",
                Triple(cameraAccessor, "setRotation", "(FF)V") to "invokeSetRotation",
                Triple(cameraAccessor, "setPosition", "(Lnet/minecraft/world/phys/Vec3;)V") to
                    "invokeSetPosition",
                Triple(cameraAccessor, "move", "(DDD)V") to "invokeMove",
                Triple(
                    entityRendererAccessor,
                    "getBlockLightLevel",
                    "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/BlockPos;)I",
                ) to "invokeGetBlockLightLevel",
                Triple(
                    blockRayTraceAccessor,
                    "performRayTrace",
                    "(Lnet/minecraft/world/level/ClipContext;Ljava/util/function/BiFunction;" +
                        "Ljava/util/function/Function;)Ljava/lang/Object;",
                ) to "invokePerformRayTrace",
                Triple(
                    blockRayTraceAccessor,
                    "getBlockHitResult",
                    "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ClipContext;" +
                        "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)" +
                        "Lnet/minecraft/world/phys/BlockHitResult;",
                ) to "invokeGetBlockHitResult",
            )
            val accessorEntries = invokerRenames.keys.map { "${it.first}.class" }.toSet()
            val searchRoots = listOf(
                layout.buildDirectory.dir("loom-cache/remapped_working").get().asFile,
                rootProject.layout.projectDirectory.dir(".gradle/loom-cache/remapped_mods").asFile,
            )
            val candidates = searchRoots.asSequence()
                .flatMap { it.walkTopDown() }
                .filter { it.isFile && it.extension == "jar" }
                .filter { jar ->
                    runCatching {
                        ZipFile(jar).use { zip -> accessorEntries.any { zip.getEntry(it) != null } }
                    }.getOrDefault(false)
                }
                .toList()
            check(candidates.isNotEmpty()) { "Could not locate Loom's remapped Arcana JAR" }

            candidates.forEach { jar ->
                val temporary = jar.resolveSibling("${jar.name}.tmp")
                ZipInputStream(jar.inputStream().buffered()).use { zipInput ->
                    ZipOutputStream(temporary.outputStream().buffered()).use { zipOutput ->
                        var entry = zipInput.nextEntry
                        while (entry != null) {
                            zipOutput.putNextEntry(ZipEntry(entry.name))
                            if (!entry.isDirectory && entry.name.endsWith(".class")) {
                                val reader = ClassReader(zipInput.readBytes())
                                val writer = ClassWriter(0)
                                val visitor = object : ClassVisitor(Opcodes.ASM9, writer) {
                                    private var className = ""

                                    override fun visit(
                                        version: Int,
                                        access: Int,
                                        name: String,
                                        signature: String?,
                                        superName: String?,
                                        interfaces: Array<out String>?,
                                    ) {
                                        className = name
                                        super.visit(version, access, name, signature, superName, interfaces)
                                    }

                                    override fun visitMethod(
                                        access: Int,
                                        name: String,
                                        descriptor: String,
                                        signature: String?,
                                        exceptions: Array<out String>?,
                                    ): MethodVisitor {
                                        val patchedName = invokerRenames[Triple(className, name, descriptor)] ?: name
                                        val delegate = super.visitMethod(access, patchedName, descriptor, signature, exceptions)
                                        return object : MethodVisitor(Opcodes.ASM9, delegate) {
                                            override fun visitMethodInsn(
                                                opcode: Int,
                                                owner: String,
                                                invokedName: String,
                                                invokedDescriptor: String,
                                                isInterface: Boolean,
                                            ) {
                                                val patchedInvocation = invokerRenames[
                                                    Triple(owner, invokedName, invokedDescriptor)
                                                ] ?: invokedName
                                                super.visitMethodInsn(opcode, owner, patchedInvocation, invokedDescriptor, isInterface)
                                            }
                                        }
                                    }
                                }
                                reader.accept(visitor, 0)
                                zipOutput.write(writer.toByteArray())
                            } else {
                                zipInput.copyTo(zipOutput)
                            }
                            zipOutput.closeEntry()
                            entry = zipInput.nextEntry
                        }
                    }
                }
                Files.move(
                    temporary.toPath(),
                    jar.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            }
        }
    }
} else {
    null
}

apply(from = rootProject.file("gradle/tacz.gradle.kts"))

dependencies {
    minecraft("com.mojang:minecraft:$mcVersion")
    mappings(loom.officialMojangMappings())
    "forge"("net.minecraftforge:forge:$mcVersion-${prop("deps.forge")}")
    if (isGameRun) {
        project.properties.keys.filter { it.startsWith("deps.dev.") && enabled(it.removePrefix("deps.dev.")) }.sorted().forEach { key ->
            "modLocalRuntime"(prop(key)) { isTransitive = false }
        }
        if (withArcana) {
            add(arcanaRuntimeInput!!.name, prop("deps.opt.arcana"))
            "modLocalRuntime"(extractedArcanaRuntime!!)
            "localRuntime"(files(preparedArcanaBootstrap!!.flatMap { it.archiveFile }))
            "localRuntime"(files(preparedArcanaLibraries!!.flatMap { it.archiveFile }))
            "localRuntime"(prop("deps.opt.kotlin"))
        }
    }
}

java {
    withSourcesJar()
    toolchain.languageVersion = JavaLanguageVersion.of(targetJavaVersion)
}

tasks {
    if (patchArcanaRemappedInvoker != null) {
        matching { it.name == "runClient" || it.name == "runServer" }.configureEach {
            dependsOn(patchArcanaRemappedInvoker)
        }
    }

    test { useJUnitPlatform() }
    named("processGeneratedResources") { enabled = false }
    withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
    processResources {
        val props = listOf("id", "name", "authors", "description", "license").associateWith { prop("mod.$it") } +
            listOf("loaderRange", "loaderDepRange", "minecraftRange", "taczRange", "packFormat").associateWith { prop("vers.$it") } +
            ("version" to artifactVersion)
        inputs.properties(props)
        filesMatching(listOf("META-INF/mods.toml", "pack.mcmeta")) { expand(props) }
        exclude("META-INF/neoforge.mods.toml")
    }
    withType<Jar>().configureEach { archiveVersion = artifactVersion }
    jar {
        from(generatedResources) { exclude(".cache/**") }
        manifest.attributes("Implementation-Version" to artifactVersion, "MixinConfigs" to "$modId.mixins.json")
    }
}

publishMods {
    // Architectury Loom's final (remapped) artifact - not the raw jar task output.
    file = tasks.named<net.fabricmc.loom.task.RemapJarTask>("remapJar").flatMap { it.archiveFile }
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
