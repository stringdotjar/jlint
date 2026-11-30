plugins {
  id("jlint.java-library")
}

description = "Writes lint findings as console text, JSON, SARIF or GitHub Actions annotations."

dependencies {
  api(project(":jlint-api"))
  testImplementation(libs.snakeyaml.engine)
}
