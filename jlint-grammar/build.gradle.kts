plugins {
  id("jlint.java-library")
}

description = "Lightweight grammar and spelling rules for comments and documentation."

dependencies {
  api(project(":jlint-api"))
  implementation(project(":jlint-doc"))
}

dependencies {
  testImplementation(project(":jlint-engine"))
}
