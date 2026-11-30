plugins {
  id("jlint.application")
}

description = "The jlint command-line interface."

dependencies {
  implementation(project(":jlint-engine"))
  implementation(project(":jlint-report"))
  runtimeOnly(project(":jlint-rules"))
  runtimeOnly(project(":jlint-grammar"))
}

application {
  mainClass = "io.github.stringdotjar.jlint.cli.Main"
  applicationName = "jlint"
}
