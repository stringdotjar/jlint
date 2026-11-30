plugins {
  id("jlint.java-library")
}

description = "Optional grammar rules backed by LanguageTool."

dependencies {
  api(project(":jlint-grammar"))
}
