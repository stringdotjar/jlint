plugins {
  id("jlint.application")
  alias(libs.plugins.shadow)
}

description = "The jlint command-line interface."

// The modules whose preset fragments (jlint/presets/*.yml) end up in the fat jar. Keep it in sync with the
// dependencies below: a fragment names rules, so a module that is not in the jar must not contribute one.
val presetModules = listOf("jlint-config", "jlint-rules", "jlint-grammar")

dependencies {
  implementation(project(":jlint-api"))
  implementation(project(":jlint-config"))
  implementation(project(":jlint-engine"))
  implementation(project(":jlint-doc"))
  implementation(project(":jlint-report"))
  runtimeOnly(project(":jlint-rules"))
  runtimeOnly(project(":jlint-grammar"))
}

application {
  mainClass = "io.github.stringdotjar.jlint.cli.Main"
  applicationName = "jlint"
}

val toolVersion = project.version.toString()

val versionFile = tasks.register<WriteProperties>("versionFile") {
  destinationFile = layout.buildDirectory.file("generated/version/jlint-cli.properties")
  property("version", toolVersion)
}

tasks.processResources {
  from(versionFile)
}

val presetIndex = tasks.register<WriteProperties>("presetIndex") {
  destinationFile = layout.buildDirectory.file("generated/presets/jlint-presets.properties")
  presetModules.forEachIndexed { number, module -> property("module.$number", module) }
}

// The runnable jar: every dependency inside, with the META-INF/services files of all rule providers merged.
// A jar cannot hold several files with the same name, so the preset fragments of the modules (which share the
// name jlint/presets/recommended.yml) are stored under META-INF/jlint-presets/<module>/ instead, and the
// PresetLoader class finds them again at run time.
val fatJar = tasks.shadowJar
fatJar.configure {
  archiveClassifier = "all"
  exclude("jlint/presets/**")
  presetModules.forEach { module ->
    val fragments = rootProject.file("$module/src/main/resources/jlint/presets")
    if (fragments.isDirectory) {
      from(fragments) { into("META-INF/jlint-presets/$module/jlint/presets") }
    }
  }
  from(presetIndex) { into("META-INF/jlint-presets") }
  duplicatesStrategy = DuplicatesStrategy.INCLUDE
  mergeServiceFiles()
  manifest {
    attributes("Main-Class" to "io.github.stringdotjar.jlint.cli.Main")
  }
}

// The plain jar stays the Maven Central artifact. The fat jar and the zip are built for GitHub releases.
val distribution = tasks.register<Zip>("cliZip") {
  group = "distribution"
  description = "Builds the release zip: the fat jar plus the bin/jlint and bin/jlint.bat wrappers."
  archiveBaseName = "jlint"
  archiveClassifier = ""
  val root = "jlint-$toolVersion"
  into(root) {
    from(fatJar) { into("lib") }
    from("src/dist/scripts") {
      into("bin")
      filePermissions { unix("rwxr-xr-x") }
    }
    from(rootProject.file("LICENSE"))
    from(rootProject.file("README.md"))
  }
}

tasks.assemble {
  dependsOn(fatJar, distribution)
}

tasks.named("distZip") { enabled = false }
tasks.named("distTar") { enabled = false }
tasks.named("shadowDistZip") { enabled = false }
tasks.named("shadowDistTar") { enabled = false }

tasks.test {
  dependsOn(fatJar)
  inputs.file(fatJar.flatMap { it.archiveFile })
  systemProperty("jlint.fatJar", fatJar.get().archiveFile.get().asFile.absolutePath)
}
