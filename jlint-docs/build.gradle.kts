plugins {
  id("jlint.java-conventions")
}

description = "Generates reference documentation for rules and the configuration schema."

// The generator finds rules through the ServiceLoader, so every rule module only needs to be on the run time class
// path. Keep this list in sync with the rule modules that ship with jlint.
dependencies {
  implementation(project(":jlint-api"))
  implementation(project(":jlint-config"))
  runtimeOnly(project(":jlint-engine"))
  runtimeOnly(project(":jlint-rules"))
  runtimeOnly(project(":jlint-grammar"))
  runtimeOnly(project(":jlint-languagetool"))
}

val docsDirectory = rootProject.layout.projectDirectory.dir("docs")
val generatorClasspath = sourceSets.main.map { it.runtimeClasspath }

tasks.register<JavaExec>("generateDocs") {
  group = "documentation"
  description = "Generates the rule reference, presets, configuration reference and JSON Schema into docs/."
  classpath(generatorClasspath)
  mainClass = "io.github.stringdotjar.jlint.docs.Main"
  args("generate", docsDirectory.asFile.absolutePath)
}

val checkDocs = tasks.register<JavaExec>("checkDocs") {
  group = LifecycleBasePlugin.VERIFICATION_GROUP
  description = "Fails when the committed docs/ differ from what generateDocs would write."
  classpath(generatorClasspath)
  mainClass = "io.github.stringdotjar.jlint.docs.Main"
  val scratch = layout.buildDirectory.dir("tmp/checkDocs/docs")
  val stamp = layout.buildDirectory.file("checkDocs/current.txt")
  inputs.files(docsDirectory).withPropertyName("docs")
  outputs.file(stamp)
  args("check", docsDirectory.asFile.absolutePath, scratch.get().asFile.absolutePath, stamp.get().asFile.absolutePath)
}

tasks.named("check") {
  dependsOn(checkDocs)
}
