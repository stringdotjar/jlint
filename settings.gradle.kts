pluginManagement {
  includeBuild("build-logic")
  repositories {
    gradlePluginPortal()
    mavenCentral()
  }
}

dependencyResolutionManagement {
  repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
  repositories {
    mavenCentral()
  }
}

rootProject.name = "jlint"

include(
  "jlint-api",
  "jlint-config",
  "jlint-engine",
  "jlint-doc",
  "jlint-rules",
  "jlint-grammar",
  "jlint-languagetool",
  "jlint-report",
  "jlint-cli",
  "jlint-gradle",
  "jlint-gradle-worker",
  "jlint-docs",
)
