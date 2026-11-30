plugins {
  id("jlint.java-library")
}

description = "Parses Javadoc and comments into the prose model used by documentation and grammar rules."

dependencies {
  api(project(":jlint-api"))
}
