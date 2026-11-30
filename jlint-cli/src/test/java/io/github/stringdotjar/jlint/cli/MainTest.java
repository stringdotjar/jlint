/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MainTest {

  @TempDir
  Path dir;

  Project project;

  @BeforeEach
  void setUp() throws IOException {
    project = new Project(dir);
  }

  @Test
  void noArgumentsPrintUsageAndFail() {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    int status = Main.run(new String[] {}, new PrintStream(out, true, StandardCharsets.UTF_8),
        new PrintStream(err, true, StandardCharsets.UTF_8));
    assertEquals(Main.EXIT_USAGE, status);
    assertEquals("", out.toString(StandardCharsets.UTF_8));
    assertEquals(Main.USAGE, err.toString(StandardCharsets.UTF_8));
  }

  @Test
  void helpGoesToStdout() {
    Project.Result result = project.run("--help");
    assertEquals(0, result.status());
    assertEquals(Main.USAGE, result.out());
    assertEquals(0, project.run("-h").status());
  }

  @Test
  void everyCommandHasHelp() {
    for (String command : new String[] {"check", "fix", "baseline", "explain", "rules", "schema", "init"}) {
      Project.Result result = project.run(command, "--help");
      assertEquals(0, result.status(), command);
      assertTrue(result.out().startsWith("Usage: jlint " + command), command);
      assertTrue(result.out().contains("Global options"), command);
    }
    assertEquals(0, project.run("--quiet", "check", "-h").status());
  }

  @Test
  void versionIsPrinted() {
    Project.Result result = project.run("--version");
    assertEquals(0, result.status());
    assertTrue(result.out().startsWith("jlint "));
    assertEquals(result.out(), project.run("rules", "--version").out());
  }

  @Test
  void unknownCommandsAndOptionsAreSuggested() {
    Project.Result command = project.run("chekc");
    assertEquals(2, command.status());
    assertTrue(command.err().contains("Unknown command 'chekc'. Did you mean 'check'?"));
    Project.Result option = project.run("check", "--max-warning", "3");
    assertEquals(2, option.status());
    assertTrue(option.err().contains("Did you mean '--max-warnings'?"));
    assertEquals(2, project.run("check", "-x").status());
    assertEquals(2, project.run("--bogus").status());
    assertEquals(2, project.run("--no-cache", "stray").status());
  }

  @Test
  void optionValuesAreValidated() {
    assertTrue(project.run("check", "--format").err().contains("needs a value"));
    assertTrue(project.run("check", "--changed=yes").err().contains("does not take a value"));
    assertEquals(2, project.run("--config").status());
  }

  @Test
  void globalOptionsMayComeFirst() throws IOException {
    project.write("src/A.java", "class A { // TODO\n}\n");
    assertEquals(1, project.run("--base-dir", dir.toString(), "--no-cache", "check", "src").status());
    assertEquals(1, project.run("--base-dir=" + dir, "check", "--no-cache", "src").status());
  }

  @Test
  void doubleDashEndsOptions() throws IOException {
    project.write("src/A.java", "class A {}\n");
    assertEquals(2, project.run("check", "--no-cache", "--", "--weird-name").status());
    assertEquals(0, project.run("check", "--no-cache", "--", "src").status());
  }

  @Test
  void aSingleDashIsAPositionalWord() {
    assertEquals(2, project.run("check", "--no-cache", "-").status());
  }

  @Test
  void rulesPathMustExist() {
    Project.Result result = project.run("rules", "--rules-path", "missing.jar");
    assertEquals(2, result.status());
    assertTrue(result.err().contains("rules path"));
  }
}
