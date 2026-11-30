/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigScannerTest {

  @TempDir
  Path dir;

  private Path write(String name, String text) throws IOException {
    Path file = dir.resolve(name);
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
    return file;
  }

  @Test
  void collectsExtendedFilesAndSkipsPresets() throws IOException {
    write("a.yml", "extends: [\"jlint:strict\", sub/b.yml]\n");
    write("sub/b.yml", "extends: [c.yml]\n");
    write("sub/c.yml", "rules: {}\n");
    ConfigInfo info = ConfigScanner.scan(dir.resolve("a.yml"));
    assertEquals(3, info.files().size());
    assertTrue(info.files().contains(dir.resolve("sub/c.yml").toString()));
    assertFalse(info.languageTool());
    assertEquals("", info.baseline());
  }

  @Test
  void lastFileThatSetsLanguageToolWins() throws IOException {
    write("a.yml", "extends: [b.yml]\n");
    write("b.yml", "grammar:\n  languagetool:\n    enabled: true\n");
    assertTrue(ConfigScanner.scan(dir.resolve("a.yml")).languageTool());
    write("a.yml", "extends: [b.yml]\ngrammar:\n  languagetool:\n    enabled: false\n");
    assertFalse(ConfigScanner.scan(dir.resolve("a.yml")).languageTool());
  }

  @Test
  void baselineIsResolvedAgainstItsFileAndListed() throws IOException {
    write("conf/a.yml", "baseline: ../known.yml\n");
    ConfigInfo info = ConfigScanner.scan(dir.resolve("conf/a.yml"));
    String expected = dir.resolve("known.yml").toString();
    assertEquals(expected, info.baseline());
    assertTrue(info.files().contains(expected));
  }

  @Test
  void cyclesAndBrokenFilesAreTolerated() throws IOException {
    write("a.yml", "extends: [b.yml, missing.yml]\n");
    write("b.yml", "extends: [a.yml]\n");
    ConfigInfo info = ConfigScanner.scan(dir.resolve("a.yml"));
    assertEquals(3, info.files().size());
    write("a.yml", "extends: [unclosed\n");
    assertEquals(1, ConfigScanner.scan(dir.resolve("a.yml")).files().size());
    write("a.yml", "- just\n- a list\n");
    assertEquals(1, ConfigScanner.scan(dir.resolve("a.yml")).files().size());
  }

  @Test
  void oddTypesAreIgnored() throws IOException {
    write("a.yml", "extends: 5\ngrammar: 3\nbaseline: 7\n");
    ConfigInfo info = ConfigScanner.scan(dir.resolve("a.yml"));
    assertEquals(1, info.files().size());
    assertEquals("", info.baseline());
  }

  @Test
  void valueSourceReturnsNoneWithoutAFile() {
    assertEquals(ConfigInfo.NONE, ConfigInfo.NONE);
    assertTrue(ConfigInfo.NONE.files().isEmpty());
  }
}
