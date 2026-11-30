// Root project: aggregates test coverage from every module and enforces the coverage floor.
plugins {
  base
  jacoco
  `jacoco-report-aggregation`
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
