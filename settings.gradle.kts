pluginManagement {
	repositories {
		maven("https://maven.fabricmc.net/") { name = "Fabric" }
		maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
		maven("https://maven.kikugie.dev/snapshots") { name = "KikuGie Snapshots" }
		maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
		mavenCentral()
		gradlePluginPortal()
	}
}

plugins {
	// Multi-version preprocessor: one source tree, `//? if >=1.21.9 {` comments for version-specific code.
	id("dev.kikugie.stonecutter") version "0.10"
	// Picks the right Loom variant per version (remapping Loom for 1.21.x, plain Loom for unobfuscated 26.x).
	id("dev.kikugie.loom-back-compat") version "0.4.3"
}

stonecutter {
	create(rootProject) {
		// Each version needs versions/<version>/gradle.properties (Fabric API, compat range).
		versions("1.21.10", "1.21.11", "26.1.2")
		// The version the code in src/ is written for (what you see in the IDE by default).
		vcsVersion = "1.21.11"
	}
}

rootProject.name = "void-client-fabric"
