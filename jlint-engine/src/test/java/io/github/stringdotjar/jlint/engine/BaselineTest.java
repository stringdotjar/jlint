/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.LineIndex;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.SourceRange;
import io.github.stringdotjar.jlint.config.JlintConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BaselineTest {

  @TempDir
  Path dir;

  private final RuleRegistry registry = Fx.registry(Fx.text("todo", "TODO"));

  private Linter linter(String yaml) {
    JlintConfig config = Fx.config(registry, dir, yaml);
    return new Linter(registry, config);
  }

  @Test
  void roundTripHidesKnownFindings() throws IOException {
    Fx.write(dir, "A.java", "class A {\n  int a; // TODO\n  int b; // TODO\n}\n");
    Path file = dir.resolve("jlint-baseline.yml");
    Baseline written = linter("").writeBaseline(Fx.request(dir).build(), Path.of("jlint-baseline.yml"));
    assertEquals(2, written.entries().size());
    assertEquals(written.entries(), Baseline.read(file).entries());
    LintResult result = linter("").lint(Fx.request(dir).baseline(file).build());
    assertTrue(result.findings().isEmpty());
    assertEquals(2, result.baselined());
  }

  @Test
  void writeBaselineIgnoresAnExistingBaseline() throws IOException {
    Fx.write(dir, "A.java", "class A { // TODO\n}\n");
    Path file = dir.resolve("jlint-baseline.yml");
    Files.writeString(file, "version: 1\nentries: []\n");
    Baseline baseline = linter("baseline: jlint-baseline.yml\n").writeBaseline(Fx.request(dir).build(), file);
    assertEquals(1, baseline.entries().size());
  }

  @Test
  void toleratesLineShiftsAndReindenting() throws IOException {
    Path source = Fx.write(dir, "A.java", "class A {\n  int a; // TODO\n}\n");
    Path file = dir.resolve("jlint-baseline.yml");
    linter("").writeBaseline(Fx.request(dir).build(), file);
    Files.writeString(source, "// new header\n\nclass A {\n      int a; // TODO\n}\n");
    LintResult result = linter("").lint(Fx.request(dir).baseline(file).build());
    assertTrue(result.findings().isEmpty());
    assertEquals(1, result.baselined());
  }

  @Test
  void changedLinesAreNewFindings() throws IOException {
    Path source = Fx.write(dir, "A.java", "class A {\n  int a; // TODO\n}\n");
    Path file = dir.resolve("jlint-baseline.yml");
    linter("").writeBaseline(Fx.request(dir).build(), file);
    Files.writeString(source, "class A {\n  int renamed; // TODO\n}\n");
    LintResult result = linter("").lint(Fx.request(dir).baseline(file).build());
    assertEquals(1, result.findings().size());
    assertEquals(0, result.baselined());
  }

  @Test
  void identicalEntriesAreCounted() throws IOException {
    Path source = Fx.write(dir, "A.java", "class A {\n  // TODO\n  // TODO\n}\n");
    Path file = dir.resolve("jlint-baseline.yml");
    linter("").writeBaseline(Fx.request(dir).build(), file);
    Files.writeString(source, "class A {\n  // TODO\n  // TODO\n  // TODO\n}\n");
    LintResult result = linter("").lint(Fx.request(dir).baseline(file).build());
    assertEquals(1, result.findings().size());
    assertEquals(2, result.baselined());
  }

  @Test
  void configuredBaselineIsUsedAndCanBeDisabled() throws IOException {
    Fx.write(dir, "A.java", "class A { // TODO\n}\n");
    linter("").writeBaseline(Fx.request(dir).build(), dir.resolve("jlint-baseline.yml"));
    Linter linter = linter("baseline: jlint-baseline.yml\n");
    assertTrue(linter.lint(Fx.request(dir).build()).findings().isEmpty());
    assertEquals(1, linter.lint(Fx.request(dir).useBaseline(false).build()).findings().size());
  }

  @Test
  void mergeReplacesOnlyTheCoveredFilesAndKeepsTheOthers() throws IOException {
    Fx.write(dir, "one/A.java", "class A { // TODO\n}\n");
    Fx.write(dir, "two/B.java", "class B { // TODO\n}\n");
    Path file = dir.resolve("shared.yml");
    LintRequest one = LintRequest.builder().baseDirectory(dir).root(Path.of("one")).build();
    LintRequest two = LintRequest.builder().baseDirectory(dir).root(Path.of("two")).build();
    assertEquals(1, linter("").mergeBaseline(one, file).entries().size());
    Baseline both = linter("").mergeBaseline(two, file);
    assertEquals(List.of("one/A.java", "two/B.java"), both.entries().stream().map(Baseline.Entry::file).toList());
    Fx.write(dir, "one/A.java", "class A {\n}\n");
    Baseline fixed = linter("").mergeBaseline(one, file);
    assertEquals(List.of("two/B.java"), fixed.entries().stream().map(Baseline.Entry::file).toList());
    assertEquals(fixed.entries(), Baseline.read(file).entries());
  }

  @Test
  void mergeDropsEntriesOfFilesThatNoLongerExist() throws IOException {
    Fx.write(dir, "one/A.java", "class A { // TODO\n}\n");
    Path gone = Fx.write(dir, "two/B.java", "class B { // TODO\n}\n");
    Path file = dir.resolve("shared.yml");
    linter("").mergeBaseline(LintRequest.builder().baseDirectory(dir).root(Path.of("two")).build(), file);
    Files.delete(gone);
    Baseline merged = linter("").mergeBaseline(LintRequest.builder().baseDirectory(dir).root(Path.of("one")).build(), file);
    assertEquals(List.of("one/A.java"), merged.entries().stream().map(Baseline.Entry::file).toList());
  }

  @Test
  void mergeCreatesMissingAndEmptyFilesAndRejectsBrokenOnes() throws IOException {
    Fx.write(dir, "A.java", "class A { // TODO\n}\n");
    Path empty = Files.createFile(dir.resolve("empty.yml"));
    assertEquals(1, linter("").mergeBaseline(Fx.request(dir).build(), empty).entries().size());
    assertEquals(1, linter("").mergeBaseline(Fx.request(dir).build(), Path.of("sub/new.yml")).entries().size());
    Path broken = dir.resolve("broken.yml");
    Files.writeString(broken, "version: 9\n");
    assertThrows(IOException.class, () -> linter("").mergeBaseline(Fx.request(dir).build(), broken));
  }

  @Test
  void concurrentMergesIntoOneFileLoseNothing() throws Exception {
    int projects = 8;
    for (int i = 0; i < projects; i++) {
      Fx.write(dir, "p" + i + "/A.java", "class A { // TODO\n}\n");
    }
    Path file = dir.resolve("shared.yml");
    ExecutorService pool = Executors.newFixedThreadPool(projects);
    try {
      List<Future<Baseline>> runs = new ArrayList<>();
      for (int i = 0; i < projects; i++) {
        LintRequest request = LintRequest.builder().baseDirectory(dir).root(Path.of("p" + i)).build();
        runs.add(pool.submit(() -> linter("").mergeBaseline(request, file)));
      }
      for (Future<Baseline> run : runs) {
        run.get();
      }
    } finally {
      pool.shutdown();
    }
    assertEquals(projects, Baseline.read(file).entries().size());
  }

  @Test
  void conventionalBaselineNextToTheConfigIsUsedWithANote() throws IOException {
    Fx.write(dir, "A.java", "class A { // TODO\n}\n");
    linter("").writeBaseline(Fx.request(dir).build(), dir.resolve("jlint-baseline.yml"));
    LintResult used = linter("").lint(Fx.request(dir).build());
    assertTrue(used.findings().isEmpty());
    assertEquals(1, used.baselined());
    assertEquals(1, used.notes().size());
    assertTrue(used.notes().get(0).contains("next to the configuration"), used.notes().get(0));
    LintResult off = linter("").lint(Fx.request(dir).useBaseline(false).build());
    assertEquals(1, off.findings().size());
    assertTrue(off.notes().isEmpty());
  }

  @Test
  void noBaselineFileAndNoSettingMeansNoBaselineAndNoNote() {
    Fx.write(dir, "A.java", "class A { // TODO\n}\n");
    LintResult result = linter("").lint(Fx.request(dir).build());
    assertEquals(1, result.findings().size());
    assertTrue(result.notes().isEmpty());
  }

  @Test
  void missingBaselineFileGivesANote() {
    Fx.write(dir, "A.java", "class A { // TODO\n}\n");
    LintResult result = linter("").lint(Fx.request(dir).baseline(dir.resolve("nope.yml")).build());
    assertEquals(1, result.findings().size());
    assertEquals(1, result.notes().size());
  }

  @Test
  void brokenBaselineFileFailsTheRun() throws IOException {
    Fx.write(dir, "A.java", "class A {}\n");
    Path file = dir.resolve("bad.yml");
    Files.writeString(file, "version: 7\n");
    assertThrows(LintException.class, () -> linter("").lint(Fx.request(dir).baseline(file).build()));
  }

  @Test
  void outputIsStableAndSorted() throws IOException {
    Fx.write(dir, "B.java", "class B { // TODO\n}\n");
    Fx.write(dir, "A.java", "class A { // TODO\n  int \"x\"; // TODO\n}\n");
    Baseline baseline = linter("").writeBaseline(Fx.request(dir).build(), dir.resolve("b.yml"));
    String yaml = baseline.toYaml();
    assertTrue(yaml.startsWith("version: 1\nentries:\n  - file: \"A.java\"\n"));
    assertTrue(yaml.indexOf("\"A.java\"") < yaml.indexOf("\"B.java\""));
    assertEquals(yaml, Baseline.parse(yaml, "x").toYaml());
    assertEquals(yaml, Files.readString(dir.resolve("b.yml")));
  }

  @Test
  void emptyBaselineRoundTrips() throws IOException {
    Baseline empty = Baseline.of(List.of(), dir);
    assertEquals("version: 1\nentries: []\n", empty.toYaml());
    assertTrue(Baseline.parse(empty.toYaml(), "x").entries().isEmpty());
    assertTrue(Baseline.parse("version: 1\n", "x").entries().isEmpty());
  }

  @Test
  void specialCharactersSurviveTheYamlRoundTrip() throws IOException {
    String message = "Quote \" backslash \\ tab \t newline \n bell \u0007 sep   done: #x";
    Path file = dir.resolve("A.java");
    Finding finding = new Finding("todo", Level.WARN, message, file, SourceRange.of(LineIndex.of("x"), 0, 1));
    Baseline baseline = Baseline.of(List.of(finding), dir, _ -> "x");
    Baseline parsed = Baseline.parse(baseline.toYaml(), "x");
    assertEquals(message, parsed.entries().getFirst().message());
    assertEquals("A.java", parsed.entries().getFirst().file());
  }

  @Test
  void filesOutsideTheBaseDirectoryKeepTheirAbsolutePath() throws IOException {
    Path other = Files.createTempDirectory(dir, "other");
    Path file = Fx.write(other, "A.java", "x\n");
    Finding finding = new Finding("todo", Level.WARN, "m", file, SourceRange.of(LineIndex.of("x\n"), 0, 1));
    Baseline baseline = Baseline.of(List.of(finding), dir.resolve("sub"));
    assertEquals(file.toString(), baseline.entries().getFirst().file());
  }

  @Test
  void invalidFilesAreRejected() {
    assertThrows(IOException.class, () -> Baseline.parse("a: [", "x"));
    assertThrows(IOException.class, () -> Baseline.parse("- 1", "x"));
    assertThrows(IOException.class, () -> Baseline.parse("version: 2\nentries: []", "x"));
    assertThrows(IOException.class, () -> Baseline.parse("version: 1\nentries: 3", "x"));
    assertThrows(IOException.class, () -> Baseline.parse("version: 1\nentries:\n  - file: a\n", "x"));
    assertThrows(IOException.class, () -> Baseline.parse("version: 1\nentries:\n  - 5\n", "x"));
    assertThrows(IOException.class, () -> Baseline.read(dir.resolve("absent.yml")));
  }

  @Test
  void lineHashIgnoresSurroundingWhitespaceOnly() {
    String source = "  a b  \na b\na  b\n";
    LineIndex lines = LineIndex.of(source);
    assertEquals(Baseline.lineHash(source, lines, 0), Baseline.lineHash(source, lines, 9));
    assertFalse(Baseline.lineHash(source, lines, 0).equals(Baseline.lineHash(source, lines, 12)));
    assertEquals(16, Baseline.lineHash(source, lines, source.length()).length());
  }
}
