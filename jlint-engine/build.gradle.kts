plugins {
  id("jlint.java-library")
}

description = "Parses Java sources and runs the configured rules over them."

dependencies {
  api(project(":jlint-api"))
  api(project(":jlint-config"))
  implementation(project(":jlint-doc"))
  implementation(libs.snakeyaml.engine)
}
