plugins {
  id("jlint.java-library")
}

description = "The built-in jlint rule set."

dependencies {
  api(project(":jlint-api"))
  implementation(project(":jlint-doc"))
  testImplementation(project(":jlint-engine"))
  testImplementation(project(":jlint-doc"))
}
