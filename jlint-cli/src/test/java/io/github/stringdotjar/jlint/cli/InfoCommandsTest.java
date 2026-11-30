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

class InfoCommandsTest {

  @TempDir
  Path dir;

  Project project;

  @BeforeEach
  void setUp() throws IOException {
    project = new Project(dir);
  }

  @Test
  void explainPrintsEverythingAboutARule() {
    Project.Result result = project.run("explain", "fixture/no-todo");
    assertEquals(0, result.status());
    String out = result.out();
    assertTrue(out.startsWith("fixture/no-todo\n"));
    assertTrue(out.contains("Finds TODO markers."));
    assertTrue(out.contains("Category:      style"));
    assertTrue(out.contains("Tier:          syntax"));
    assertTrue(out.contains("Default level: error"));
    assertTrue(out.contains("Provided by:   cli-test"));
    assertTrue(out.contains("Reports every TODO and offers to replace it."));
    assertTrue(out.contains("  level (enum) default: error"));
    assertTrue(out.contains("  word (enum) default: \"DONE\""));
    assertTrue(out.contains("Allowed values: DONE, FINISHED"));
    assertTrue(out.contains("  skip (string list) default: []"));
    assertTrue(out.contains("  Bad: A marker is left.\n      int a; // TODO"));
    assertTrue(out.contains("  Good\n      int a;"));
    assertTrue(out.contains("  Good (with word: DONE)\n      int b;"));
  }

  @Test
  void explainWithoutOptionsOrExamplesIsShort() {
    Project.Result result = project.run("explain", "fixture/no-fixme");
    assertEquals(0, result.status());
    assertFalse(result.out().contains("Examples"));
  }

  @Test
  void explainSuggestsCloseIds() {
    Project.Result result = project.run("explain", "fixture/no-tood");
    assertEquals(2, result.status());
    assertEquals("", result.out());
    assertTrue(result.err().contains("Unknown rule 'fixture/no-tood'. Did you mean 'fixture/no-todo'?"));
    assertEquals(2, project.run("explain").status());
    assertEquals(2, project.run("explain", "a", "b").status());
  }

  @Test
  void rulesListsEveryRule() {
    Project.Result result = project.run("rules");
    assertEquals(0, result.status());
    String[] lines = result.out().split("\n");
    assertTrue(lines[0].startsWith("RULE") && lines[0].contains("SUMMARY"));
    assertTrue(result.out().contains("fixture/no-todo"));
    assertTrue(result.out().contains("jlint/parse-error"));
    assertTrue(result.out().contains("naming"));
    assertTrue(result.out().contains("spelling"));
    assertEquals(0, project.run("rules", "--format", "text").status());
  }

  @Test
  void rulesCanPrintJson() {
    Project.Result result = project.run("rules", "--format", "json");
    assertEquals(0, result.status());
    assertTrue(result.out().startsWith("["));
    assertTrue(result.out().contains("\"id\": \"fixture/no-todo\""));
    assertTrue(result.out().contains("\"provider\": \"cli-test\""));
    assertEquals(2, project.run("rules", "--format", "yaml").status());
    assertEquals(2, project.run("rules", "extra").status());
  }

  @Test
  void schemaPrintsTheJsonSchema() throws IOException {
    Project.Result result = project.run("schema");
    assertEquals(0, result.status());
    assertTrue(result.out().contains("\"$schema\""));
    assertTrue(result.out().contains("fixture/no-todo"));
    assertTrue(result.out().endsWith("}\n"));
    assertEquals(0, project.run("schema", "--output", "out/schema.json").status());
    assertEquals(result.out(), project.read("out/schema.json"));
  }

  @Test
  void initWritesAStarterConfigThatLoads() throws IOException {
    Files.delete(dir.resolve("jlint.yml"));
    Project.Result result = project.run("init");
    assertEquals(0, result.status());
    assertEquals(InitCommand.TEMPLATE, project.read("jlint.yml"));
    project.write("src/A.java", "class A {}\n");
    assertEquals(0, project.check("src").status());
  }

  @Test
  void initRefusesToOverwrite() throws IOException {
    Project.Result result = project.run("init");
    assertEquals(2, result.status());
    assertTrue(result.err().contains("already exists. Use --force"));
    assertEquals(Project.CONFIG, project.read("jlint.yml"));
    assertEquals(0, project.run("init", "--force").status());
    assertEquals(InitCommand.TEMPLATE, project.read("jlint.yml"));
    assertEquals(2, project.run("init", "extra", "--force").status());
  }

  @Test
  void initRefusesWhenTheYamlSpellingExists() throws IOException {
    Files.delete(dir.resolve("jlint.yml"));
    project.write("jlint.yaml", "extends: []\n");
    assertEquals(2, project.run("init").status());
  }
}
