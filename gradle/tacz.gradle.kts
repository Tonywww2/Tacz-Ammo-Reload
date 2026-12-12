import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipFile

// Shared dependency conventions. An applied script has no loader plugin on its classpath.
val forge = project.name.endsWith("-forge")
fun prop(key: String) = project.property(key).toString()
// ModStitch already reserves curse.maven for its own Cursemaven repository.
if (forge) repositories {
    exclusiveContent {
        forRepository { maven("https://www.cursemaven.com") { name = "CurseMaven" } }
        filter { includeGroup("curse.maven") }
    }
}

// Keep the development classpath aligned with the selected official jar, including both Lua libraries.
// Defer resolution until Loom has finished configuring its repositories.
val tacz = configurations.detachedConfiguration(dependencies.create(prop("deps.mod.tacz"))).apply {
    isTransitive = false
}
val nestedDir by lazy { rootProject.file(".gradle/${prop("mod.id")}/${project.name}/${tacz.singleFile.nameWithoutExtension}") }

fun nestedJar(archive: File, prefix: String): File = ZipFile(archive).use { zip ->
    val entry = zip.entries().asSequence().single {
        it.name.startsWith("META-INF/jarjar/$prefix-") && it.name.endsWith(".jar")
    }
    val output = nestedDir.resolve("${entry.crc}/${entry.name.substringAfterLast('/')}")
    if (!output.isFile || output.length() != entry.size) {
        output.parentFile.mkdirs()
        zip.getInputStream(entry).use { Files.copy(it, output.toPath(), StandardCopyOption.REPLACE_EXISTING) }
    }
    output
}

val lua by lazy { listOf("luaj-core", "luaj-jse").map { nestedJar(tacz.singleFile, it) } }
val sbm by lazy { nestedJar(tacz.singleFile, "simplebedrockmodel") }
dependencies {
    project.properties.keys.filter { it.startsWith("deps.mod.") }.sorted().forEach { key ->
        add(if (forge) "modImplementation" else "implementation", prop(key))
    }
    add("compileOnly", files(provider { lua }))
    if (forge) {
        // NeoForge loads Jar-in-Jar in development. Loom needs explicit libraries and a remapped SBM.
        add("modRuntimeOnly", files(provider { sbm }))
        add("forgeRuntimeLibrary", files(provider {
            lua + listOf(nestedJar(sbm, "mae"), nestedJar(tacz.singleFile, "commons-math3"), nestedJar(tacz.singleFile, "bcel"))
        }))
        val mixinExtras = "io.github.llamalad7:mixinextras-common:${prop("deps.mixinExtras")}"
        add("forgeRuntimeLibrary", mixinExtras)
    }
    add("testImplementation", platform("org.junit:junit-bom:${prop("test.junit")}"))
    add("testImplementation", "org.junit.jupiter:junit-jupiter")
    add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher")
}
