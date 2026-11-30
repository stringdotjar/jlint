plugins {
  id("jlint.java-library")
}

description = "Loading, validating and merging jlint.yml configuration files."

dependencies {
  api(project(":jlint-api"))
  implementation(libs.snakeyaml.engine)
  testImplementation(libs.snakeyaml.engine)
}
