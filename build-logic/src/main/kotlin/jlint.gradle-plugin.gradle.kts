// A published Gradle plugin module. The Gradle Plugin Portal upload (publishPlugins) only works with portal keys.
plugins {
  id("jlint.java-conventions")
  `java-gradle-plugin`
  id("jlint.publishing")
  id("com.gradle.plugin-publish")
}
