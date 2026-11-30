// Shared Java settings for every jlint module: toolchain, compiler flags, tests, coverage and Javadoc.
plugins {
  `java-library`
  jacoco
}

val libs = the<VersionCatalogsExtension>().named("libs")

java {
  toolchain {
    languageVersion = JavaLanguageVersion.of(25)
  }
}

dependencies {
  "compileOnlyApi"(libs.findLibrary("jspecify").get())
  "testImplementation"(platform(libs.findLibrary("junit-bom").get()))
  "testImplementation"(libs.findLibrary("junit-jupiter").get())
  "testRuntimeOnly"(libs.findLibrary("junit-platform-launcher").get())
  "testCompileOnly"(libs.findLibrary("jspecify").get())
}

jacoco {
  toolVersion = libs.findVersion("jacoco").get().requiredVersion
}

tasks.withType<JavaCompile>().configureEach {
  options.encoding = "UTF-8"
  options.release = 25
  options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing", "-Xlint:-serial"))
}

tasks.withType<Test>().configureEach {
  useJUnitPlatform()
  finalizedBy(tasks.named("jacocoTestReport"))
}

tasks.named<JacocoReport>("jacocoTestReport") {
  reports {
    xml.required = true
    html.required = true
  }
}

tasks.withType<Javadoc>().configureEach {
  // Javadoc fails on a module whose only source is package-info.java, so skip it until real types exist.
  val documentedTypes = source.filter { it.name != "package-info.java" }
  onlyIf("the module has types to document") { !documentedTypes.isEmpty }
  options.encoding = "UTF-8"
  isFailOnError = true
  (options as StandardJavadocDocletOptions).apply {
    charSet = "UTF-8"
    docEncoding = "UTF-8"
    memberLevel = JavadocMemberLevel.PUBLIC
    addBooleanOption("Xdoclint:all", true)
    addBooleanOption("Werror", true)
    addBooleanOption("quiet", true)
  }
}

tasks.named("check") {
  dependsOn(tasks.named("javadoc"))
}

tasks.withType<Jar>().configureEach {
  manifest {
    attributes(
      "Automatic-Module-Name" to "io.github.stringdotjar." + project.name.replace('-', '.'),
      "Implementation-Title" to project.name,
      "Implementation-Version" to project.version.toString(),
    )
  }
}
