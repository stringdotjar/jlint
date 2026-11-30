plugins {
  id("jlint.java-library")
}

description = "Runs jlint inside the forked worker process of the Gradle plugin."

dependencies {
  implementation(project(":jlint-engine"))
  implementation(project(":jlint-doc"))
  implementation(project(":jlint-report"))
  // The contract types come from the plugin jar, which Gradle puts on the worker class path by itself.
  compileOnly(project(":jlint-gradle"))
  compileOnly(gradleApi())
  testImplementation(project(":jlint-gradle"))
  testImplementation(gradleApi())
}

tasks.test {
  jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED")
}
