plugins {
  id("jlint.gradle-plugin")
}

description = "The jlint Gradle plugin."

dependencies {
  implementation(project(":jlint-engine"))
  implementation(project(":jlint-report"))
  implementation(project(":jlint-rules"))
  implementation(project(":jlint-grammar"))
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
