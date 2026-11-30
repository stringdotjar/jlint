// Root project: aggregates test coverage from every module and enforces the coverage floor.
plugins {
  base
  `java-base`
  jacoco
  `jacoco-report-aggregation`
  // Loaded here once, not applied, so every module shares one copy of these plugins' classes. Without this, a module
  // with an extra plugin gets its own class loader and the publishing plugin's shared build service breaks.
  id("jlint.java-library") apply false
  alias(libs.plugins.shadow) apply false
}

val minimumLineCoverage = "0.70".toBigDecimal()
val minimumBranchCoverage = "0.60".toBigDecimal()

jacoco {
  toolVersion = libs.versions.jacoco.get()
}

dependencies {
  subprojects.forEach { jacocoAggregation(project(it.path)) }
}

reporting {
  reports {
    create<JacocoCoverageReport>("testCodeCoverageReport") {
      testSuiteName = "test"
    }
  }
}

val aggregatedReport = tasks.named<JacocoReport>("testCodeCoverageReport") {
  reports {
    xml.required = true
    html.required = true
  }
}

val coverageVerification = tasks.register<JacocoCoverageVerification>("coverageVerification") {
  group = LifecycleBasePlugin.VERIFICATION_GROUP
  description = "Checks that the aggregated test coverage of all modules meets the project floor."
  dependsOn(aggregatedReport)
  executionData.from(aggregatedReport.map { it.executionData })
  classDirectories.from(aggregatedReport.map { it.classDirectories })
  sourceDirectories.from(aggregatedReport.map { it.sourceDirectories })
  violationRules {
    rule {
      element = "BUNDLE"
      limit {
        counter = "LINE"
        value = "COVEREDRATIO"
        minimum = minimumLineCoverage
      }
      limit {
        counter = "BRANCH"
        value = "COVEREDRATIO"
        minimum = minimumBranchCoverage
      }
    }
  }
}

tasks.register("test") {
  group = LifecycleBasePlugin.VERIFICATION_GROUP
  description = "Runs every module's tests and verifies the aggregated coverage floor."
  dependsOn(coverageVerification)
}

tasks.named("check") {
  dependsOn(coverageVerification)
}

val jlintSelfClasspath = configurations.create("jlintSelfClasspath") {
  description = "The command-line tool with every built-in rule module, used to lint jlint's own sources."
  isCanBeConsumed = false
  isCanBeResolved = true
  attributes {
    attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
  }
}

dependencies {
  jlintSelfClasspath(project(":jlint-cli"))
}

val selfSources = subprojects.map { layout.projectDirectory.dir("${it.name}/src/main/java") }
  .filter { it.asFile.isDirectory }

val selfToolchains = extensions.getByType<JavaToolchainService>()

val selfConfig = layout.projectDirectory.file("jlint.yml")

val jlintSelf = tasks.register<JavaExec>("jlintSelf") {
  group = LifecycleBasePlugin.VERIFICATION_GROUP
  description = "Lints the main sources of every module with jlint itself, using the root jlint.yml."
  classpath = jlintSelfClasspath
  mainClass = "io.github.stringdotjar.jlint.cli.Main"
  javaLauncher = selfToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
  val report = layout.buildDirectory.file("reports/jlint-self/jlint.json")
  inputs.file(selfConfig).withPropertyName("config")
  inputs.files(selfSources).withPropertyName("sources")
  outputs.file(report)
  args("check", "--config", selfConfig.asFile.absolutePath, "--base-dir", layout.projectDirectory.asFile.absolutePath,
    "--max-warnings", "0", "--report", "json=${report.get().asFile.absolutePath}")
  args(selfSources.map { it.asFile.absolutePath })
}

tasks.register<JavaExec>("jlintSelfFix") {
  group = "formatting"
  description = "Applies the safe automatic fixes of jlint to its own main sources."
  classpath = jlintSelfClasspath
  mainClass = "io.github.stringdotjar.jlint.cli.Main"
  javaLauncher = selfToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
  args("fix", "--config", selfConfig.asFile.absolutePath, "--base-dir", layout.projectDirectory.asFile.absolutePath)
  args(selfSources.map { it.asFile.absolutePath })
}

tasks.named("check") {
  dependsOn(jlintSelf)
}
