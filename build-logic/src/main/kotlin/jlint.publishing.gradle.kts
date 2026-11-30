// Maven Central publishing. Credentials and signing keys come from Gradle properties or environment variables.
plugins {
  id("com.vanniktech.maven.publish")
}

mavenPublishing {
  publishToMavenCentral()

  val signingConfigured = providers.gradleProperty("signingInMemoryKey").isPresent ||
    providers.gradleProperty("signing.keyId").isPresent
  if (signingConfigured) {
    signAllPublications()
  }

  coordinates(project.group.toString(), project.name, project.version.toString())

  // The license, developer and SCM entries come from the POM_* properties in gradle.properties, which the
  // publishing plugin reads by itself. Only the name and the per-module description are set here.
  pom {
    name = project.name
    description = providers.provider { project.description ?: providers.gradleProperty("POM_DESCRIPTION").orNull }
  }
}

// Integration tests of the Gradle plugin resolve jlint from this repository under the root build directory.
publishing {
  repositories {
    maven {
      name = "testRepo"
      url = uri(rootProject.layout.buildDirectory.dir("test-repo"))
    }
  }
}
