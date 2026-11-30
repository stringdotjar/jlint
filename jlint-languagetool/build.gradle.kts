plugins {
  id("jlint.java-library")
}

description = "Optional grammar rules backed by LanguageTool."

dependencies {
  api(project(":jlint-api"))
  implementation(libs.languagetool.core)
  implementation(libs.languagetool.en)
  runtimeOnly(libs.slf4j.nop)

  testImplementation(project(":jlint-engine"))
  testImplementation(project(":jlint-doc"))
}
