/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PluginIntegrationTest {

  private static final String CONFIG = "extends: []\nrules:\n  fixture/no-todo: error\n";
  private static final String TODO_SOURCE = "package p;\n\npublic class A {\n  // TODO write this\n}\n";
  private static final String CLEAN_SOURCE = "package p;\n\npublic class A {}\n";

  @TempDir
  Path dir;

  private Fixture fixture(String extraBuild, String source) {
    return new Fixture(dir).project(extraBuild).write("jlint.yml", CONFIG).write("src/main/java/p/A.java", source);
  }

  @Test
  void createsTasksPerSourceSet() {
    Fixture f = fixture("", CLEAN_SOURCE);
    BuildResult result = f.run("check", "--dry-run");
    String out = result.getOutput();
    assertTrue(out.contains(":jlintMain SKIPPED"), out);
    assertTrue(out.contains(":jlintTest SKIPPED"), out);
    assertTrue(out.contains(":jlintCheck SKIPPED"), out);
  }

  @Test
  void findingsFailTheBuildAndAreReported() {
    BuildResult result = fixture("", TODO_SOURCE).fail("jlintMain");
    assertTrue(result.getOutput().contains("fixture/no-todo"), result.getOutput());
    assertTrue(result.getOutput().contains("A.java:4"), result.getOutput());
    assertTrue(result.getOutput().contains("jlint found 1 error and 0 warnings"), result.getOutput());
    assertEquals(TaskOutcome.FAILED, result.task(":jlintMain").getOutcome());
  }

  @Test
  void cleanSourcesPass() {
    BuildResult result = fixture("", CLEAN_SOURCE).run("jlintMain");
    assertEquals(TaskOutcome.SUCCESS, result.task(":jlintMain").getOutcome());
  }

  @Test
  void sourceSetsAreIndependent() {
    Fixture f = fixture("", CLEAN_SOURCE)
        .write("src/test/java/p/ATest.java", TODO_SOURCE.replace("class A", "class ATest"));
    f.run("jlintMain");
    BuildResult result = f.fail("jlintCheck", "--continue");
    assertEquals(TaskOutcome.FAILED, result.task(":jlintTest").getOutcome());
    assertTrue(result.getOutput().contains("ATest.java"), result.getOutput());
  }

  @Test
  void ignoreFailuresKeepsTheBuildGreen() {
    BuildResult result = fixture("jlint { ignoreFailures = true }", TODO_SOURCE).run("jlintMain");
    assertEquals(TaskOutcome.SUCCESS, result.task(":jlintMain").getOutcome());
    assertTrue(result.getOutput().contains("fixture/no-todo"), result.getOutput());
  }

  @Test
  void maxWarningsDecidesWhenWarningsFail() {
    String config = "extends: []\nrules:\n  fixture/no-todo: warn\n";
    Fixture f = fixture("jlint { maxWarnings = 1 }", TODO_SOURCE).write("jlint.yml", config);
    BuildResult pass = f.run("jlintMain");
    assertEquals(TaskOutcome.SUCCESS, pass.task(":jlintMain").getOutcome());
    f.write("src/main/java/p/A.java", TODO_SOURCE.replace("}", "  // TODO and this\n}"));
    BuildResult fail = f.fail("jlintMain");
    assertTrue(fail.getOutput().contains("more than the allowed 1 warning)"), fail.getOutput());
    f.write("build.gradle", f.read("build.gradle").replace("maxWarnings = 1", "maxWarnings = 5"));
    assertEquals(TaskOutcome.SUCCESS, f.run("jlintMain").task(":jlintMain").getOutcome());
  }

  @Test
  void invalidConfigurationListsEveryProblem() {
    Fixture f = fixture("", CLEAN_SOURCE).write("jlint.yml",
        "extends: []\nrules:\n  fixture/nope: error\n  fixture/also-nope: warn\nbogus: 1\n");
    BuildResult result = f.fail("jlintMain");
    String out = result.getOutput();
    assertTrue(out.contains("Invalid jlint configuration:"), out);
    assertTrue(out.contains("jlint.yml:3:3"), out);
    assertTrue(out.contains("jlint.yml:4:3"), out);
    assertTrue(out.contains("jlint.yml:5:1"), out);
  }

  @Test
  void writesEveryReportFormat() {
    String build = """
        jlint {
          ignoreFailures = true
          reports {
            json { required = true }
            sarif { required = true }
            github { required = true }
            console { outputLocation = layout.buildDirectory.dir('texts') }
          }
        }
        """;
    Fixture f = fixture(build, TODO_SOURCE);
    BuildResult result = f.run("jlintMain");
    assertFalse(result.getOutput().contains("A.java:4: "), result.getOutput());
    assertTrue(f.read("build/reports/jlint/jlintMain.json").contains("fixture/no-todo"));
    assertTrue(f.read("build/reports/jlint/jlintMain.sarif").contains("2.1.0"));
    assertTrue(result.getOutput().contains("::error"), result.getOutput());
    assertTrue(f.read("build/texts/jlintMain.txt").contains("fixture/no-todo"));
  }

  @Test
  void failureNamesTheReportFile() {
    BuildResult result = fixture("jlint { reports { json { required = true } } }", TODO_SOURCE).fail("jlintMain");
    assertTrue(result.getOutput().contains("jlintMain.json"), result.getOutput());
    assertTrue(result.getOutput().contains("jlint found 1 error"), result.getOutput());
  }

  @Test
  void taskLevelReportOverridesTheDefault() {
    String build = """
        jlint { ignoreFailures = true }
        tasks.named('jlintMain') {
          reports.json { required = true; outputLocation = layout.buildDirectory.file('custom/out.json') }
        }
        """;
    Fixture f = fixture(build, TODO_SOURCE);
    f.run("jlintMain");
    assertTrue(f.exists("build/custom/out.json"));
  }

  @Test
  void fixChangesFilesAndPreviewPrintsADiff() {
    Fixture f = fixture("", TODO_SOURCE);
    BuildResult dry = f.run("jlintFixMain", "--preview");
    assertTrue(f.read("src/main/java/p/A.java").contains("TODO"));
    assertTrue(dry.getOutput().contains("+  // DONE write this"), dry.getOutput());
    assertTrue(dry.getOutput().contains("-  // TODO write this"), dry.getOutput());
    BuildResult real = f.run("jlintFix");
    assertTrue(f.read("src/main/java/p/A.java").contains("DONE"));
    assertTrue(real.getOutput().contains("Applied 1 fix"), real.getOutput());
    assertEquals(TaskOutcome.SUCCESS, f.run("jlintMain").task(":jlintMain").getOutcome());
  }

  @Test
  void aggregateFixAcceptsPreviewAndPassesItToEverySourceSet() {
    Fixture f = fixture("", TODO_SOURCE)
        .write("src/test/java/p/ATest.java", TODO_SOURCE.replace("class A", "class ATest"));
    BuildResult dry = f.run("jlintFix", "--preview");
    assertTrue(f.read("src/main/java/p/A.java").contains("TODO"));
    assertTrue(f.read("src/test/java/p/ATest.java").contains("TODO"));
    assertTrue(dry.getOutput().contains("Would apply 1 fix"), dry.getOutput());
    assertTrue(dry.getOutput().contains("A.java"), dry.getOutput());
    assertTrue(dry.getOutput().contains("ATest.java"), dry.getOutput());
    f.run("jlintFix");
    assertTrue(f.read("src/main/java/p/A.java").contains("DONE"));
    assertTrue(f.read("src/test/java/p/ATest.java").contains("DONE"));
  }

  @Test
  void gradleKeepsDryRunForItself() {
    BuildResult result = fixture("", TODO_SOURCE).run("jlintFix", "--dry-run");
    assertTrue(result.getOutput().contains(":jlintFix SKIPPED"), result.getOutput());
    assertFalse(result.getOutput().contains("Would apply"), result.getOutput());
  }

  @Test
  void baselineSilencesExistingFindings() {
    Fixture f = fixture("jlint { baseline = layout.projectDirectory.file('base.yml') }", TODO_SOURCE);
    f.fail("jlintMain");
    BuildResult written = f.run("jlintBaseline");
    assertTrue(f.read("base.yml").contains("fixture/no-todo"));
    assertTrue(written.getOutput().contains("now holds 1 baseline entry"), written.getOutput());
    assertEquals(TaskOutcome.SUCCESS, f.run("jlintMain").task(":jlintMain").getOutcome());
    f.write("src/main/java/p/A.java", TODO_SOURCE.replace("}", "  // TODO new one\n}"));
    f.fail("jlintMain");
  }

  @Test
  void baselineNamedInTheConfigurationIsUsedAndTracked() {
    Fixture f = fixture("", TODO_SOURCE).write("jlint.yml", CONFIG + "baseline: known.yml\n");
    f.run("jlintBaselineMain");
    assertTrue(f.exists("known.yml"));
    assertEquals(TaskOutcome.SUCCESS, f.run("jlintMain").task(":jlintMain").getOutcome());
  }

  @Test
  void defaultBaselineFileIsWrittenToTheProjectDirectory() {
    Fixture f = fixture("", TODO_SOURCE);
    f.run("jlintBaselineMain");
    assertTrue(f.exists("jlint-baseline.yml"));
  }

  @Test
  void baselineNextToTheConfigurationIsUsedWithoutSettingIt() {
    Fixture f = fixture("", TODO_SOURCE);
    f.fail("jlintMain");
    f.run("jlintBaselineMain");
    BuildResult checked = f.run("jlintMain");
    assertEquals(TaskOutcome.SUCCESS, checked.task(":jlintMain").getOutcome());
    assertTrue(checked.getOutput().contains("because it sits next to the configuration"), checked.getOutput());
  }

  @Test
  void useBaselineFalseReportsEverythingAgain() {
    Fixture f = fixture("", TODO_SOURCE);
    f.run("jlintBaselineMain");
    f.run("jlintMain");
    Fixture off = f.project("jlint { useBaseline = false }");
    BuildResult result = off.fail("jlintMain");
    assertTrue(result.getOutput().contains("jlint found 1 error"), result.getOutput());
    assertFalse(result.getOutput().contains("sits next to the configuration"), result.getOutput());
  }

  private Fixture twoProjects() {
    Fixture f = fixture("", CLEAN_SOURCE);
    String build = f.read("build.gradle");
    f.write("settings.gradle", f.read("settings.gradle") + "include 'a', 'b'\n");
    f.write("a/build.gradle", build).write("b/build.gradle", build);
    f.write("a/src/main/java/p/A.java", TODO_SOURCE).write("b/src/main/java/p/B.java",
        TODO_SOURCE.replace("class A", "class B"));
    return f;
  }

  @Test
  void subprojectsShareOneBaselineFileWithoutOverwritingEachOther() {
    Fixture f = twoProjects();
    f.fail("jlintCheck", "--continue");
    BuildResult written = f.run("jlintBaseline", "--parallel");
    String baseline = f.read("jlint-baseline.yml");
    assertTrue(baseline.contains("\"a/src/main/java/p/A.java\""), baseline);
    assertTrue(baseline.contains("\"b/src/main/java/p/B.java\""), baseline);
    assertFalse(f.exists("a/jlint-baseline.yml"));
    assertTrue(written.getOutput().contains("now holds"), written.getOutput());
    assertEquals(TaskOutcome.SUCCESS, f.run("jlintCheck").task(":a:jlintMain").getOutcome());
  }

  @Test
  void baselineNamedInTheSharedConfigurationHoldsEverySubproject() {
    Fixture f = twoProjects().write("jlint.yml", CONFIG + "baseline: shared.yml\n");
    f.run("jlintBaseline", "--parallel");
    String baseline = f.read("shared.yml");
    assertTrue(baseline.contains("a/src/main/java/p/A.java") && baseline.contains("b/src/main/java/p/B.java"),
        baseline);
    f.run("jlintCheck");
  }

  @Test
  void recordingOneSubprojectKeepsTheEntriesOfTheOthers() {
    Fixture f = twoProjects();
    f.run("jlintBaseline");
    f.write("a/src/main/java/p/A.java", CLEAN_SOURCE);
    f.run(":a:jlintBaseline");
    String baseline = f.read("jlint-baseline.yml");
    assertFalse(baseline.contains("a/src/main/java/p/A.java"), baseline);
    assertTrue(baseline.contains("\"b/src/main/java/p/B.java\""), baseline);
    f.run("jlintCheck");
  }

  @Test
  void secondRunIsUpToDate() {
    Fixture f = fixture("jlint { ignoreFailures = true }", TODO_SOURCE);
    assertEquals(TaskOutcome.SUCCESS, f.run("jlintMain").task(":jlintMain").getOutcome());
    assertEquals(TaskOutcome.UP_TO_DATE, f.run("jlintMain").task(":jlintMain").getOutcome());
    f.write("src/main/java/p/A.java", CLEAN_SOURCE);
    assertEquals(TaskOutcome.SUCCESS, f.run("jlintMain").task(":jlintMain").getOutcome());
  }

  @Test
  void changingTheConfigurationRerunsTheTask() {
    Fixture f = fixture("jlint { ignoreFailures = true }", TODO_SOURCE);
    f.run("jlintMain");
    f.write("jlint.yml", CONFIG + "exclude:\n  - \"**/A.java\"\n");
    assertEquals(TaskOutcome.SUCCESS, f.run("jlintMain").task(":jlintMain").getOutcome());
  }

  @Test
  void extendedFilesAreInputs() {
    Fixture f = fixture("jlint { ignoreFailures = true }", TODO_SOURCE).write("jlint.yml",
        "extends:\n  - base-rules.yml\n").write("base-rules.yml", "extends: []\nrules:\n  fixture/no-todo: error\n");
    f.run("jlintMain");
    assertEquals(TaskOutcome.UP_TO_DATE, f.run("jlintMain").task(":jlintMain").getOutcome());
    f.write("base-rules.yml", "extends: []\nrules:\n  fixture/no-todo: warn\n");
    assertEquals(TaskOutcome.SUCCESS, f.run("jlintMain").task(":jlintMain").getOutcome());
  }

  @Test
  void resultsComeFromTheBuildCacheAfterClean() {
    String build = "jlint { ignoreFailures = true; reports { json { required = true } } }";
    Fixture f = fixture(build, TODO_SOURCE);
    assertEquals(TaskOutcome.SUCCESS, f.run("jlintMain", "--build-cache").task(":jlintMain").getOutcome());
    f.run("clean");
    BuildResult cached = f.run("jlintMain", "--build-cache");
    assertEquals(TaskOutcome.FROM_CACHE, cached.task(":jlintMain").getOutcome());
    assertTrue(f.read("build/reports/jlint/jlintMain.json").contains("fixture/no-todo"));
  }

  @Test
  void consoleOnlyRunsAreCacheable() {
    Fixture f = fixture("jlint { ignoreFailures = true }", TODO_SOURCE);
    f.run("jlintMain", "--build-cache");
    f.run("clean");
    assertEquals(TaskOutcome.FROM_CACHE, f.run("jlintMain", "--build-cache").task(":jlintMain").getOutcome());
  }

  @Test
  void worksWithTheConfigurationCache() {
    Fixture f = fixture("jlint { ignoreFailures = true }", TODO_SOURCE);
    BuildResult first = f.run("jlintMain", "--configuration-cache");
    assertTrue(first.getOutput().contains("Configuration cache entry stored"), first.getOutput());
    f.write("src/main/java/p/A.java", TODO_SOURCE + "// more\n");
    BuildResult second = f.run("jlintMain", "--configuration-cache");
    assertTrue(second.getOutput().contains("Reusing configuration cache"), second.getOutput());
    assertEquals(TaskOutcome.SUCCESS, second.task(":jlintMain").getOutcome());
    assertTrue(second.getOutput().contains("fixture/no-todo"), second.getOutput());
  }

  @Test
  void typedTierGetsTheCompileClasspath() {
    String config = "extends: []\nrules:\n  fixture/typed: warn\n";
    String build = "jlint { typed = true }\ndependencies { implementation files('"
        + Fixture.libJar().toString().replace('\\', '/') + "') }\n";
    String source = "package p;\n\nimport fixture.Lib;\n\npublic class A {\n  Lib lib;\n}\n";
    Fixture f = fixture(build, source).write("jlint.yml", config);
    BuildResult result = f.run("jlintMain");
    assertTrue(result.getOutput().contains("typed:resolved Lib"), result.getOutput());
    assertEquals(TaskOutcome.SUCCESS, result.task(":compileJava") == null ? TaskOutcome.SUCCESS
        : result.task(":compileJava").getOutcome());
  }

  @Test
  void typedRulesAreSkippedWhenTypedIsOff() {
    String config = "extends: []\nrules:\n  fixture/typed: warn\n";
    Fixture f = fixture("", "package p;\n\npublic class A {}\n").write("jlint.yml", config);
    BuildResult result = f.run("jlintMain");
    assertFalse(result.getOutput().contains("typed:"), result.getOutput());
    assertTrue(result.getOutput().contains("fixture/typed"), result.getOutput());
  }

  @Test
  void workerRunsOnTheProjectToolchain() {
    String config = "extends: []\nrules:\n  fixture/jdk: info\n";
    Fixture f = fixture("", CLEAN_SOURCE).write("jlint.yml", config);
    BuildResult result = f.run("jlintMain");
    assertTrue(result.getOutput().contains("worker-jdk=25"), result.getOutput());
  }

  @Test
  void olderToolchainFallsBackToAJdkThatCanRunTheLinter() {
    String config = "extends: []\nrules:\n  fixture/jdk: info\n";
    Fixture f = new Fixture(dir).project("", "21", null).write("jlint.yml", config)
        .write("src/main/java/p/A.java", CLEAN_SOURCE);
    BuildResult result = f.run("jlintMain");
    assertTrue(result.getOutput().contains("worker-jdk=25"), result.getOutput());
  }

  @Test
  void projectWithoutToolchainUsesTheCurrentJvm() {
    String config = "extends: []\nrules:\n  fixture/jdk: info\n";
    Fixture f = new Fixture(dir).project("", null, null).write("jlint.yml", config)
        .write("src/main/java/p/A.java", CLEAN_SOURCE);
    BuildResult result = f.run("jlintMain");
    assertTrue(result.getOutput().contains("worker-jdk=" + Runtime.version().feature()), result.getOutput());
  }
}
