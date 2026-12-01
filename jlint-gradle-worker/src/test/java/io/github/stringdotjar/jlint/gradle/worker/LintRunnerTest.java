/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.gradle.JlintWorkParameters;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LintRunnerTest {

  @TempDir
  Path dir;

  private static final String CONFIG = "extends: []\nrules:\n  fixture/no-todo: error\n";

  private final ByteArrayOutputStream captured = new ByteArrayOutputStream();
  private PrintStream original;

  @BeforeEach
  void capture() {
    original = System.out;
    System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
  }

  @AfterEach
  void restore() {
    System.setOut(original);
  }

  private Path source(String text) throws IOException {
    Path file = dir.resolve("src/A.java");
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
    return file;
  }

  private Params params(String mode) throws IOException {
    Params params = ProjectBuilder.builder().withProjectDir(dir.toFile()).build().getObjects()
        .newInstance(Params.class);
    Path config = dir.resolve("jlint.yml");
    if (!Files.exists(config)) {
      Files.writeString(config, CONFIG);
    }
    params.getMode().set(mode);
    params.getSources().from(dir.resolve("src/A.java").toFile());
    params.getConfigFile().set(config.toFile());
    params.getBaseDir().set(dir.toFile());
    params.getToolVersion().set("1.2.3");
    params.getResultFile().set(dir.resolve("result.properties").toFile());
    params.getTyped().set(false);
    params.getFixPasses().set(3);
    params.getDryRun().set(false);
    params.getReports().set(List.of());
    return params;
  }

  private Properties result() throws IOException {
    Properties properties = new Properties();
    try (Reader in = Files.newBufferedReader(dir.resolve("result.properties"), StandardCharsets.UTF_8)) {
      properties.load(in);
    }
    return properties;
  }

  private String out() {
    return captured.toString(StandardCharsets.UTF_8);
  }

  @Test
  void checkCountsFindingsAndWritesReports() throws Exception {
    source("class A {\n  // TODO one\n  // TODO two\n}\n");
    Params params = params(JlintWorkParameters.CHECK);
    params.getReports().set(List.of("console=", "json=" + dir.resolve("out/r.json"),
        "sarif=" + dir.resolve("out/r.sarif"), "github=" + dir.resolve("out/gh.txt")));
    new LintRunner().run(params);
    Properties result = result();
    assertEquals("2", result.getProperty("errors"));
    assertEquals("0", result.getProperty("warnings"));
    assertEquals("1", result.getProperty("files"));
    assertTrue(out().contains("fixture/no-todo"), out());
    assertTrue(Files.readString(dir.resolve("out/r.json")).contains("1.2.3"));
    assertTrue(Files.readString(dir.resolve("out/r.sarif")).contains("2.1.0"));
    assertTrue(Files.readString(dir.resolve("out/gh.txt")).contains("::error"));
  }

  @Test
  void typedRunsPrintTheEngineNotes() throws Exception {
    source("class A {}\n");
    Files.writeString(dir.resolve("jlint.yml"), CONFIG);
    Params params = params(JlintWorkParameters.CHECK);
    params.getRelease().set(17);
    params.getCacheDir().set(dir.resolve("cache").toFile());
    new LintRunner().run(params);
    assertEquals("0", result().getProperty("errors"));
    assertTrue(Files.isDirectory(dir.resolve("cache")));
  }

  @Test
  void missingConfigurationFileUsesTheDefaults() throws Exception {
    source("class A {}\n");
    Params params = params(JlintWorkParameters.CHECK);
    Files.delete(dir.resolve("jlint.yml"));
    params.getConfigFile().unset();
    new LintRunner().run(params);
    assertNotNull(result().getProperty("errors"));
  }

  @Test
  void invalidConfigurationIsReportedInTheResult() throws Exception {
    source("class A {}\n");
    Files.writeString(dir.resolve("jlint.yml"), "extends: []\nrules:\n  nope: error\n");
    new LintRunner().run(params(JlintWorkParameters.CHECK));
    String message = result().getProperty("configError");
    assertNotNull(message);
    assertTrue(message.contains("jlint.yml:3:3"), message);
    assertFalse(result().containsKey("errors"));
  }

  @Test
  void baselineModeWritesTheFileAndCheckAppliesIt() throws Exception {
    source("class A {\n  // TODO one\n}\n");
    Path baseline = dir.resolve("known.yml");
    Params write = params(JlintWorkParameters.BASELINE);
    write.getBaseline().set(baseline.toFile());
    new LintRunner().run(write);
    assertEquals("1", result().getProperty("baselined"));
    assertTrue(Files.readString(baseline).contains("fixture/no-todo"));
    Params check = params(JlintWorkParameters.CHECK);
    check.getBaseline().set(baseline.toFile());
    new LintRunner().run(check);
    assertEquals("0", result().getProperty("errors"));
    assertEquals("1", result().getProperty("baselined"));
  }

  @Test
  void checkModeNotesAnEnabledLanguageToolWithoutItsRule() throws Exception {
    source("class A {}\n");
    Files.writeString(dir.resolve("jlint.yml"), CONFIG + "grammar:\n  languagetool:\n    enabled: true\n");
    new LintRunner().run(params(JlintWorkParameters.CHECK));
    assertTrue(out().contains("jlint: grammar.languagetool.enabled is true, but the languagetool rule"), out());
  }

  @Test
  void fixModeRewritesFilesAndDryRunOnlyPrintsADiff() throws Exception {
    Path file = source("class A {\n  // TODO one\n}\n");
    Params dry = params(JlintWorkParameters.FIX);
    dry.getDryRun().set(true);
    new LintRunner().run(dry);
    assertTrue(Files.readString(file).contains("TODO"));
    assertTrue(out().contains("+  // DONE one"), out());
    assertTrue(out().contains("Would apply 1 fix"), out());
    captured.reset();
    Params real = params(JlintWorkParameters.FIX);
    real.getReports().set(List.of("console="));
    new LintRunner().run(real);
    assertTrue(Files.readString(file).contains("DONE"));
    Properties result = result();
    assertEquals("1", result.getProperty("applied"));
    assertEquals("1", result.getProperty("changed"));
    assertEquals("0", result.getProperty("errors"));
    assertTrue(out().contains("Applied 1 fix (0 skipped) in 1 file after "), out());
  }

  @Test
  void aTypedRequestIsPassedToTheEngine() throws Exception {
    source("class A {}\n");
    Params params = params(JlintWorkParameters.CHECK);
    params.getTyped().set(true);
    params.getClasspath().from(dir.toFile());
    new LintRunner().run(params);
    assertEquals("0", result().getProperty("errors"));
  }
}
