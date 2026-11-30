/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MainTest {

  private final ByteArrayOutputStream out = new ByteArrayOutputStream();
  private final ByteArrayOutputStream err = new ByteArrayOutputStream();

  @Test
  void badUsageExitsWithTwo() throws IOException {
    assertEquals(Main.EXIT_USAGE, run());
    assertEquals(Main.EXIT_USAGE, run("generate"));
    assertEquals(Main.EXIT_USAGE, run("check", "docs"));
    assertEquals(Main.EXIT_USAGE, run("publish", "docs"));
    assertTrue(err.toString(StandardCharsets.UTF_8).contains("Usage:"));
  }

  @Test
  void generatedDocsPassTheCheck(@TempDir Path dir) throws IOException {
    Path docs = dir.resolve("docs");
    Path stamp = dir.resolve("stamp/current.txt");
    assertEquals(Main.EXIT_OK, run("generate", docs.toString()));
    assertTrue(Files.isRegularFile(docs.resolve("rules/README.md")));
    assertEquals(Main.EXIT_OK, run("check", docs.toString(), dir.resolve("fresh").toString(), stamp.toString()));
    assertTrue(Files.isRegularFile(stamp));
    assertTrue(Files.isRegularFile(dir.resolve("fresh/configuration.md")));
  }

  @Test
  void staleDocsFailTheCheck(@TempDir Path dir) throws IOException {
    Path docs = dir.resolve("docs");
    Path fresh = dir.resolve("fresh");
    assertEquals(Main.EXIT_OK, run("generate", docs.toString()));
    Files.writeString(docs.resolve("presets.md"), "edited", StandardCharsets.UTF_8);
    Files.createDirectories(fresh);
    Files.writeString(fresh.resolve("leftover.md"), "old", StandardCharsets.UTF_8);
    Path stamp = dir.resolve("stamp.txt");
    assertEquals(Main.EXIT_STALE, run("check", docs.toString(), fresh.toString(), stamp.toString()));
    String message = err.toString(StandardCharsets.UTF_8);
    assertTrue(message.contains("presets.md"), message);
    assertTrue(message.contains("./gradlew generateDocs"), message);
    assertFalse(Files.exists(stamp));
    assertFalse(Files.exists(fresh.resolve("leftover.md")));
    assertEquals(Main.EXIT_STALE, run("check", dir.resolve("missing").toString(), fresh.toString()));
  }

  private int run(String... args) throws IOException {
    return Main.run(args, new PrintStream(out, true, StandardCharsets.UTF_8),
        new PrintStream(err, true, StandardCharsets.UTF_8));
  }
}
