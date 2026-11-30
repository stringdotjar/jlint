/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FatJarTest {

  private static final String SERVICE = "META-INF/services/io.github.stringdotjar.jlint.api.RuleProvider";

  @TempDir
  Path dir;

  private static Path jar() {
    return Path.of(System.getProperty("jlint.fatJar"));
  }

  private int java(StringBuilder output, String... args) throws IOException, InterruptedException {
    String[] command = new String[args.length + 3];
    command[0] = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    command[1] = "-jar";
    command[2] = jar().toString();
    System.arraycopy(args, 0, command, 3, args.length);
    Process process = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).start();
    output.append(new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
    assertTrue(process.waitFor(120, TimeUnit.SECONDS));
    return process.exitValue();
  }

  @Test
  void theServiceFilesOfEveryProviderAreMerged() throws IOException {
    try (ZipFile zip = new ZipFile(jar().toFile())) {
      ZipEntry entry = zip.getEntry(SERVICE);
      try (InputStream in = zip.getInputStream(entry)) {
        String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(text.contains("io.github.stringdotjar.jlint.engine.EngineRuleProvider"));
        assertTrue(text.contains("io.github.stringdotjar.jlint.rules.code.CodeRuleProvider"));
        assertTrue(text.contains("io.github.stringdotjar.jlint.grammar.GrammarProvider"));
      }
      assertTrue(zip.getEntry("jlint-cli.properties") != null);
    }
  }

  @Test
  void theJarRunsAndFindsAllRules() throws Exception {
    StringBuilder out = new StringBuilder();
    assertEquals(0, java(out, "rules"));
    assertTrue(out.toString().contains("jlint/parse-error"));
    assertTrue(out.toString().contains("naming"));
    assertTrue(out.toString().contains("spelling"));
  }

  @Test
  void presetFragmentsOfAllModulesAreMerged() throws Exception {
    Files.writeString(dir.resolve("A.java"), "class A {\n  int  X;\n}\n");
    Files.writeString(dir.resolve("strict.yml"), "extends:\n  - jlint:strict\n");
    StringBuilder out = new StringBuilder();
    assertEquals(1, java(out, "check", "--no-cache", "--config", "strict.yml", "A.java"));
    assertTrue(out.toString().contains("error [naming]"), out.toString());
  }

  @Test
  void theJarLintsFilesAndKnowsItsVersion() throws Exception {
    Files.writeString(dir.resolve("A.java"), "class A {\n  int  X;\n}\n");
    StringBuilder out = new StringBuilder();
    assertEquals(0, java(out, "check", "--no-cache", "A.java"));
    assertTrue(out.toString().contains("[naming]"), out.toString());
    StringBuilder version = new StringBuilder();
    assertEquals(0, java(version, "--version"));
    assertTrue(version.toString().startsWith("jlint "));
    assertTrue(!version.toString().contains("$"));
  }
}
