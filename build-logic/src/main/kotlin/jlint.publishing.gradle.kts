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

  pom {
    name = project.name
    description = providers.gradleProperty("POM_DESCRIPTION")
    url = providers.gradleProperty("POM_URL")
    licenses {
      license {
        name = providers.gradleProperty("POM_LICENSE_NAME")
        url = providers.gradleProperty("POM_LICENSE_URL")
        distribution = "repo"
      }
    }
    developers {
      developer {
        id = providers.gradleProperty("POM_DEVELOPER_ID")
        name = providers.gradleProperty("POM_DEVELOPER_NAME")
      }
    }
    scm {
      url = providers.gradleProperty("POM_SCM_URL")
      connection = providers.gradleProperty("POM_SCM_CONNECTION")
      developerConnection = providers.gradleProperty("POM_SCM_DEV_CONNECTION")
    }
  }
}
