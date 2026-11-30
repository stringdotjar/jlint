plugins {
  id("jlint.java-library")
}

description = "Optional grammar rules backed by LanguageTool."

dependencies {
  api(project(":jlint-api"))
  implementation(libs.languagetool.core)
  implementation(libs.languagetool.en)

  testImplementation(project(":jlint-engine"))
  testImplementation(project(":jlint-doc"))
}
