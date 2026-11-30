/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CheckCommandTest {

  @TempDir
  Path dir;

  Project project;

  @BeforeEach
  void setUp() throws IOException {
    project = new Project(dir);
  }

  @Test
  void cleanSourcesExitZero() throws IOException {
    project.write("src/A.java", "class A {}\n");
    Project.Result result = project.check("src");
    assertEquals(0, result.status());
    assertTrue(result.out().contains("No problems found."));
  }

  @Test
  void errorsExitOne() throws IOException {
    project.write("src/A.java", "class A { // TODO\n}\n");
    Project.Result result = project.check("src");
    assertEquals(1, result.status());
    assertTrue(result.out().contains("src/A.java:1:14: error [fixture/no-todo] Found TODO."), result.out());
  }

  @Test
  void defaultPathIsTheBaseDirectory() throws IOException {
    project.write("deep/A.java", "class A { // TODO\n}\n");
    assertEquals(1, project.check().status());
  }

  @Test
  void warningsOnlyExitZeroUnlessOverMaxWarnings() throws IOException {
    project.write("src/A.java", "class A { // FIXME\n}\n");
    assertEquals(0, project.check("src").status());
    assertEquals(0, project.check("src", "--max-warnings", "1").status());
    Project.Result over = project.check("src", "--max-warnings", "0");
    assertEquals(1, over.status());
    assertTrue(over.err().contains("1 warning exceeds the limit of 0"));
  }

  @Test
  void invalidMaxWarningsIsAUsageError() {
    assertEquals(2, project.check("--max-warnings", "many").status());
    Project.Result negative = project.check("--max-warnings=-3");
    assertEquals(2, negative.status());
    assertTrue(negative.err().contains("must not be negative"));
  }

  @Test
  void jsonFormatGoesToStdout() throws IOException {
    project.write("src/A.java", "class A { // TODO\n}\n");
    Project.Result result = project.check("--format", "json", "src");
    assertEquals(1, result.status());
    assertTrue(result.out().startsWith("{"));
    assertTrue(result.out().contains("fixture/no-todo"));
  }

  @Test
  void enabledLanguageToolWithoutItsRuleAddsOneNote() throws IOException {
    project.write("jlint.yml", Project.CONFIG + "grammar:\n  languagetool:\n    enabled: true\n");
    project.write("src/A.java", "class A {}\n");
    Project.Result result = project.check("src");
    assertEquals(0, result.status());
    assertTrue(result.err().contains("the languagetool rule is not installed"), result.err());
    assertTrue(result.err().contains("--rules-path"), result.err());
    assertEquals(1, result.err().split("not installed", -1).length - 1);
    Project.Result off = project.check("--rule", "fixture/no-todo", "src");
    assertFalse(off.err().contains("not installed"), off.err());
  }

  @Test
  void languageToolStaysQuietWhenItIsNotEnabled() throws IOException {
    project.write("src/A.java", "class A {}\n");
    assertFalse(project.check("src").err().contains("languagetool"));
  }

  @Test
  void reportOptionWritesFilesBesideTheConsole() throws IOException {
    project.write("src/A.java", "class A { // TODO\n}\n");
    Project.Result result = project.check("--report", "sarif=out/jlint.sarif", "--report=json=out/jlint.json",
        "src");
    assertEquals(1, result.status());
    assertTrue(result.out().contains("[fixture/no-todo]"));
    assertTrue(project.read("out/jlint.sarif").contains("\"version\": \"2.1.0\""));
    assertTrue(project.read("out/jlint.json").contains("fixture/no-todo"));
  }

  @Test
  void outputPairsWithThePrecedingFormat() throws IOException {
    project.write("src/A.java", "class A { // TODO\n}\n");
    Project.Result result = project.check("--format", "json", "--output", "a.json", "--format", "sarif",
        "--output", "b.sarif", "--format", "github", "src");
    assertEquals(1, result.status());
    assertTrue(result.out().startsWith("::error"));
    assertTrue(project.read("a.json").startsWith("{"));
    assertTrue(project.read("b.sarif").contains("sarif"));
  }

  @Test
  void misplacedOrConflictingReportOptionsAreUsageErrors() throws IOException {
    project.write("src/A.java", "class A {}\n");
    Project.Result lonely = project.check("--output", "a.json", "src");
    assertEquals(2, lonely.status());
    assertTrue(lonely.err().contains("needs a --format just before it"));
    Project.Result twice = project.check("--format", "json", "--format", "sarif", "src");
    assertEquals(2, twice.status());
    assertTrue(twice.err().contains("Only one report can go to the terminal"));
    assertEquals(2, project.check("--format", "xml", "src").status());
    assertEquals(2, project.check("--report", "json", "src").status());
    assertEquals(2, project.check("--report", "json=", "src").status());
  }

  @Test
  void ruleOptionRunsOnlyThoseRules() throws IOException {
    project.write("src/A.java", "class A { // TODO FIXME\n}\n");
    Project.Result result = project.check("--rule", "fixture/no-fixme", "src");
    assertEquals(0, result.status());
    assertTrue(result.out().contains("[fixture/no-fixme]"));
    assertFalse(result.out().contains("no-todo"));
  }

  @Test
  void unknownRuleSuggestsAClose() {
    Project.Result result = project.check("--rule", "fixture/no-tood");
    assertEquals(2, result.status());
    assertTrue(result.err().contains("Did you mean 'fixture/no-todo'?"));
  }

  @Test
  void baselineSilencesKnownFindings() throws IOException {
    project.write("src/A.java", "class A { // TODO\n}\n");
    assertEquals(0, project.run("baseline", "--no-cache", "--output", "known.yml", "src").status());
    assertEquals(0, project.check("--baseline", "known.yml", "src").status());
    Project.Result both = project.check("--baseline", "known.yml", "--no-baseline", "src");
    assertEquals(2, both.status());
    assertEquals(1, project.check("--no-baseline", "src").status());
  }

  @Test
  void missingBaselineIsANote() throws IOException {
    project.write("src/A.java", "class A {}\n");
    Project.Result noisy = project.check("--baseline", "none.yml", "src");
    assertEquals(0, noisy.status());
    assertTrue(noisy.err().contains("jlint: The baseline file"));
    Project.Result quiet = project.check("--quiet", "--baseline", "none.yml", "src");
    assertEquals("", quiet.err());
  }

  @Test
  void configProblemsAreUsageErrors() throws IOException {
    project.write("src/A.java", "class A {}\n");
    project.write("bad.yml", "rules:\n  no-such-rule: error\n");
    Project.Result bad = project.check("--config", "bad.yml", "src");
    assertEquals(2, bad.status());
    assertTrue(bad.err().contains("Invalid jlint configuration"));
    Project.Result missing = project.check("--config", "nope.yml", "src");
    assertEquals(2, missing.status());
    assertTrue(missing.err().contains("does not exist"));
  }

  @Test
  void explicitConfigOverridesTheSearch() throws IOException {
    project.write("src/A.java", "class A { // TODO\n}\n");
    project.write("lenient.yml", "extends: []\nrules:\n  fixture/no-todo: warn\n");
    assertEquals(0, project.check("--config", "lenient.yml", "src").status());
  }

  @Test
  void excludePatternsAreRespected() throws IOException {
    project.write("jlint.yml", Project.CONFIG + "exclude:\n  - \"gen/**\"\n");
    project.write("gen/A.java", "class A { // TODO\n}\n");
    assertEquals(0, project.check().status());
  }

  @Test
  void missingPathsAndBadReleaseAreUsageErrors() throws IOException {
    project.write("src/A.java", "class A {}\n");
    Project.Result missing = project.check("nowhere");
    assertEquals(2, missing.status());
    assertTrue(missing.err().contains("does not exist"));
    assertEquals(2, project.check("--release", "seven", "src").status());
    assertEquals(2, project.check("--release", "7", "src").status());
    assertEquals(0, project.check("--release", "21", "src").status());
    assertEquals(2, project.run("check", "--base-dir", "nothing").status());
  }

  @Test
  void typedOptionsAreAccepted() throws IOException {
    project.write("src/A.java", "class A {}\n");
    assertEquals(0, project.check("--typed", "src").status());
    assertEquals(0, project.check("--classpath", dir.toString(), "src").status());
  }

  @Test
  void singleFilesAreLinted() throws IOException {
    project.write("src/A.java", "class A { // TODO\n}\n");
    project.write("src/B.java", "class B {}\n");
    Project.Result result = project.check("src/B.java");
    assertEquals(0, result.status());
    Project.Result other = project.check("src/A.java");
    assertEquals(1, other.status());
  }

  @Test
  void theCacheDefaultsToTheBuildDirectory() throws IOException {
    project.write("src/A.java", "class A {}\n");
    Files.createDirectories(dir.resolve("build"));
    assertEquals(0, project.run("check", "src").status());
    assertTrue(Files.isDirectory(dir.resolve("build/jlint-cache")));
    assertEquals(0, project.run("check", "--clear-cache", "src").status());
    Path custom = dir.resolve("my-cache");
    assertEquals(0, project.run("check", "--cache-dir", "my-cache", "src").status());
    assertTrue(Files.isDirectory(custom));
  }

  @Test
  void theCacheFallsBackToTheTempDirectory() throws IOException {
    project.write("src/A.java", "class A {}\n");
    assertEquals(0, project.run("check", "src").status());
  }
}
