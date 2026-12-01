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

class FixAndBaselineTest {

  @TempDir
  Path dir;

  Project project;

  @BeforeEach
  void setUp() throws IOException {
    project = new Project(dir);
    project.write("src/A.java", "class A { // TODO\n}\n");
  }

  @Test
  void fixAppliesSafeFixes() throws IOException {
    Project.Result result = project.run("fix", "--no-cache", "src");
    assertEquals(0, result.status());
    assertTrue(result.err().contains("Applied 1 fix (0 skipped) in 1 file"));
    assertTrue(project.read("src/A.java").contains("// DONE"));
  }

  @Test
  void quietHidesTheCounts() throws IOException {
    Project.Result result = project.run("fix", "--quiet", "--no-cache", "src");
    assertEquals(0, result.status());
    assertEquals("", result.err());
  }

  @Test
  void dryRunPrintsADiffAndExitsOne() throws IOException {
    Project.Result result = project.run("fix", "--dry-run", "--passes", "2", "--no-cache", "src");
    assertEquals(1, result.status());
    assertTrue(result.out().contains("-class A { // TODO"));
    assertTrue(result.out().contains("+class A { // DONE"));
    assertTrue(result.err().contains("Would apply 1 fix"));
    assertTrue(project.read("src/A.java").contains("TODO"));
  }

  @Test
  void dryRunWithNothingToDoExitsZero() throws IOException {
    project.write("src/A.java", "class A {}\n");
    Project.Result result = project.run("fix", "--dry-run", "--no-cache", "src");
    assertEquals(0, result.status());
    assertEquals("", result.out());
  }

  @Test
  void remainingFindingsAreReportedAndErrorsFail() throws IOException {
    project.write("src/A.java", "class A { // FIXME\n}\n");
    project.write("jlint.yml", "extends: []\nrules:\n  fixture/no-fixme: error\n");
    Project.Result result = project.run("fix", "--no-cache", "src");
    assertEquals(1, result.status());
    assertTrue(result.out().contains("[fixture/no-fixme]"));
  }

  @Test
  void fixHonorsTheRuleSelection() throws IOException {
    Project.Result result = project.run("fix", "--rule", "fixture/no-fixme", "--no-cache", "src");
    assertEquals(0, result.status());
    assertTrue(project.read("src/A.java").contains("TODO"));
  }

  @Test
  void invalidPassesAreUsageErrors() {
    assertEquals(2, project.run("fix", "--passes", "zero").status());
    assertEquals(2, project.run("fix", "--passes", "0").status());
  }

  @Test
  void baselineWritesTheDefaultFile() throws IOException {
    Project.Result result = project.run("baseline", "--no-cache", "src");
    assertEquals(0, result.status());
    assertTrue(result.err().contains("Wrote 1 baseline entry"));
    assertTrue(project.read("jlint-baseline.yml").contains("fixture/no-todo"));
  }

  @Test
  void checkUsesTheDefaultBaselineFileUnlessTurnedOff() throws IOException {
    assertEquals(0, project.run("baseline", "--no-cache", "src").status());
    Project.Result used = project.check("src");
    assertEquals(0, used.status(), used.out());
    assertTrue(used.err().contains("because it sits next to the configuration"), used.err());
    Project.Result off = project.check("--no-baseline", "src");
    assertEquals(1, off.status());
    assertFalse(off.err().contains("sits next to the configuration"));
  }

  @Test
  void baselineUsesTheConfiguredFileAndOutputOverridesIt() throws IOException {
    project.write("jlint.yml", Project.CONFIG + "baseline: ignored/b.yml\n");
    assertEquals(0, project.run("baseline", "--no-cache", "src").status());
    assertTrue(Files.exists(dir.resolve("ignored/b.yml")));
    assertEquals(0, project.run("baseline", "--no-cache", "--output", "other.yml", "src").status());
    assertTrue(Files.exists(dir.resolve("other.yml")));
    assertEquals(0, project.check("src").status());
  }

  @Test
  void baselineFollowsTheRuleSelection() throws IOException {
    assertEquals(0, project.run("baseline", "--no-cache", "--rule", "fixture/no-fixme", "src").status());
    assertFalse(project.read("jlint-baseline.yml").contains("fixture/no-todo"));
  }

  @Test
  void baselineRejectsTheOptionsThatReadABaseline() {
    assertEquals(2, project.run("baseline", "--no-cache", "--no-baseline", "src").status());
    assertEquals(2, project.run("baseline", "--no-cache", "--baseline", "old.yml", "src").status());
    assertFalse(Files.exists(dir.resolve("jlint-baseline.yml")));
  }

  @Test
  void baselineHelpLeavesOutTheBaselineOptions() {
    Project.Result result = project.run("baseline", "--help");
    assertEquals(0, result.status());
    assertTrue(result.out().contains("--output <file>"), result.out());
    assertFalse(result.out().contains("--no-baseline"), result.out());
    assertTrue(project.run("check", "--help").out().contains("--no-baseline"));
    assertTrue(project.run("fix", "--help").out().contains("--no-baseline"));
  }
}
