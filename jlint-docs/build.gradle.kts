plugins {
  id("jlint.java-conventions")
}

description = "Generates reference documentation for rules and the configuration schema."

dependencies {
  implementation(project(":jlint-api"))
  implementation(project(":jlint-config"))
  implementation(project(":jlint-rules"))
  implementation(project(":jlint-grammar"))
}
