// Applied to every Minecraft version under versions/<version>/ (see settings.gradle.kts).
plugins {
	id("dev.kikugie.loom-back-compat")
	`maven-publish`
}

val mcVersion: String = sc.current.version
val javaVersion: Int = if (sc.current.parsed >= "26.1") 25 else 21

version = "${property("mod_version")}+$mcVersion"
group = property("maven_group") as String
base.archivesName = property("archives_base_name") as String

repositories {
	maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
	mavenCentral()
	// Orbit event bus and Starscript (MIT) used by the module system / HUD ported from Meteor Client
	maven("https://maven.meteordev.org/releases") {
		name = "MeteorDev"
		content {
			includeGroup("meteordevelopment")
			includeGroup("org.meteordev")
		}
	}
	// Baritone API (compile only): optional path manager, Excavator and Baritone settings page
	maven("https://maven.meteordev.org/snapshots") {
		name = "MeteorDevSnapshots"
		content { includeModule("meteordevelopment", "baritone") }
	}
	// MinecraftAuth (Microsoft account login) and its HTTP client, if Maven Central lags behind
	maven("https://repo.viaversion.com") {
		name = "ViaVersion"
		content {
			includeGroup("net.raphimc")
			includeGroupByRegex("net\\.lenni0451.*")
		}
	}
	// Sodium (compile only): optional compat mixins for Xray / WallHack / NoRender
	maven("https://api.modrinth.com/maven") {
		name = "Modrinth"
		content { includeGroup("maven.modrinth") }
	}
}

loom {
	splitEnvironmentSourceSets()

	mods {
		register("void_client") {
			sourceSet(sourceSets["main"])
			sourceSet(sourceSets["client"])
		}
	}
}

dependencies {
	minecraft("com.mojang:minecraft:$mcVersion")
	// Mojang names on obfuscated versions (1.21.x); 26.x is unobfuscated and already uses them.
	loomx.applyMojangMappings()
	modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
	modImplementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_version")}")
	// shipped inside the mod jar (jar-in-jar)
	implementation("meteordevelopment:orbit:${property("orbit_version")}")
	include("meteordevelopment:orbit:${property("orbit_version")}")
	implementation("org.meteordev:starscript:${property("starscript_version")}")
	include("org.meteordev:starscript:${property("starscript_version")}")
	// Account manager: Microsoft login (LGPL-3.0, https://github.com/RaphiMC/MinecraftAuth); Gson comes with Minecraft
	for (lib in listOf(
		"net.raphimc:MinecraftAuth:${property("minecraftauth_version")}",
		"net.lenni0451.commons:httpclient:${property("lenni_commons_version")}",
		"net.lenni0451.commons:gson:${property("lenni_commons_version")}",
	)) {
		implementation(lib) { isTransitive = false }
		include(lib) { isTransitive = false }
	}
	// optional at runtime: Baritone integration (PathManagers, Excavator) only loads when Baritone is installed
	modCompileOnly("meteordevelopment:baritone:${property("baritone_version")}") { isTransitive = false }
	// optional at runtime: the compat mixins only apply when Sodium is installed
	modCompileOnly("maven.modrinth:sodium:${property("sodium_version")}") { isTransitive = false }
}

// CI mixin audit (audit workflow): -PvoidAudit makes runClient apply every mixin and exit, -PvoidAudit=sodium adds Sodium
val voidAudit = providers.gradleProperty("voidAudit")
if (voidAudit.isPresent) {
	if (voidAudit.get() == "sodium") {
		dependencies { "modLocalRuntime"("maven.modrinth:sodium:${property("sodium_version")}") { isTransitive = false } }
	}
	loom.runs.named("client") { vmArg("-Dvoid.mixinAudit=true") }
}

// CI production audit (audit workflow, mode "prod"): runs the remapped release jar like a normal install (intermediary
// names, jar-in-jar libraries, Fabric API + Sodium as regular mods) instead of the dev environment of runClient
if (sc.current.parsed < "26.1") {
	val productionMods = configurations.create("productionMods") { isTransitive = false }
	dependencies {
		productionMods("net.fabricmc.fabric-api:fabric-api:${property("fabric_version")}")
		productionMods("maven.modrinth:sodium:${property("sodium_version")}")
	}
	tasks.register<net.fabricmc.loom.task.prod.ClientProductionRunTask>("runProductionClient") {
		mods.from(productionMods)
		mods.from(tasks.named<AbstractArchiveTask>("remapJar").flatMap { it.archiveFile })
		jvmArgs.add("-Dvoid.mixinAudit=true")
		runDir.set(layout.projectDirectory.dir("run-prod"))
		outputs.upToDateWhen { false } // the workflow starts it twice (relaunch with the saved HUD)
	}
}

val resourceProps = mapOf(
	"version" to project.version.toString(),
	"minecraft" to property("mc_compat").toString(),
	"java" to javaVersion.toString(),
	"loader" to property("loader_version").toString(),
)
val mixinProps = mapOf("java" to "JAVA_$javaVersion")
// main + client resources (splitEnvironmentSourceSets): fabric.mod.json and both mixin configs
tasks.withType<ProcessResources>().configureEach {
	val props = resourceProps
	inputs.properties(props)
	val mixin = mixinProps
	inputs.property("mixin_java", mixin.getValue("java"))
	filesMatching("fabric.mod.json") { expand(props) }
	filesMatching("*.mixins.json") { expand(mixin) }
}

// ship the GPL-3.0 license inside the mod jar (as LICENSE_<archivesName>)
val licenseName = "LICENSE_" + property("archives_base_name")
tasks.withType<Jar>().configureEach {
	val target = licenseName // local copy: lambdas must not capture the build script (configuration cache)
	from(rootProject.file("LICENSE")) { rename { target } }
}

tasks.withType<JavaCompile>().configureEach {
	options.encoding = "UTF-8"
	options.release = javaVersion
	options.compilerArgs.addAll(listOf("-Xmaxerrs", "2000"))
}

java {
	withSourcesJar()
	sourceCompatibility = JavaVersion.toVersion(javaVersion)
	targetCompatibility = JavaVersion.toVersion(javaVersion)
}
