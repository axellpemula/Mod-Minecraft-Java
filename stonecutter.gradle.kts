plugins {
	id("dev.kikugie.stonecutter")
}

// Version whose code is "uncommented" in src/ right now. Switch with the
// "Set active project to ..." Gradle tasks; commit only with the vcsVersion active.
stonecutter active "1.21.11"

stonecutter parameters {
	// `/*$ mc_version*/ "1.21.11"` in Java code becomes the version being built.
	swaps["mc_version"] = "\"${current.version}\";"
}
