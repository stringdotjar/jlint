plugins {
  id("jlint.gradle-plugin")
  alias(libs.plugins.pluginPublish)
}

description = "The jlint Gradle plugin."

val generatedVersion = layout.buildDirectory.dir("generated/version")

val writeVersion = tasks.register<WriteProperties>("writeVersion") {
  destinationFile = generatedVersion.map { it.file("io/github/stringdotjar/jlint/gradle/version.properties") }
  property("version", project.version.toString())
}

sourceSets.main {
  resources.srcDir(writeVersion.map { generatedVersion })
}

tasks.named<JavaCompile>("compileJava") {
  // The plugin loads on the Gradle daemon, which may run an older JDK than the 25 that runs the linter.
  options.release = 17
}

val testRepoModules = listOf(
  ":jlint-api",
  ":jlint-config",
  ":jlint-doc",
  ":jlint-engine",
  ":jlint-report",
  ":jlint-rules",
  ":jlint-grammar",
  ":jlint-gradle-worker",
)

dependencies {
  implementation(libs.snakeyaml.engine)
  testImplementation(project(":jlint-api"))
  testImplementation(gradleTestKit())
}

tasks.test {
  dependsOn(testRepoModules.map { "$it:publishAllPublicationsToTestRepoRepository" })
  systemProperty("jlint.testRepo", rootProject.layout.buildDirectory.dir("test-repo").get().asFile.absolutePath)
  systemProperty("jlint.version", project.version.toString())
  maxHeapSize = "512m"
}

gradlePlugin {
  website = "https://github.com/stringdotjar/jlint"
  vcsUrl = "https://github.com/stringdotjar/jlint"
  plugins {
    create("jlint") {
      id = "io.github.stringdotjar.jlint"
      implementationClass = "io.github.stringdotjar.jlint.gradle.JlintPlugin"
      displayName = "jlint"
      description = "Lints Java sources with a YAML-configured rule set."
      tags = listOf("java", "lint", "linter", "static-analysis", "javadoc")
    }
  }
}
