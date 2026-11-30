/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PresetLoaderTest {

  @TempDir
  Path dir;

  private void write(String relative, String text) throws IOException {
    Path file = dir.resolve(relative);
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
  }

  private List<URL> find(String name) throws IOException {
    try (URLClassLoader parent = new URLClassLoader(new URL[] {dir.toUri().toURL()}, null)) {
      return Collections.list(new PresetLoader(parent).getResources(name));
    }
  }

  @Test
  void withoutAnIndexTheLoaderBehavesLikeItsParent() throws IOException {
    write("jlint/presets/a.yml", "rules: {}\n");
    write("META-INF/jlint-presets/m1/jlint/presets/a.yml", "rules: {}\n");
    assertEquals(1, find("jlint/presets/a.yml").size());
  }

  @Test
  void relocatedFragmentsAreAddedToPresetRequests() throws IOException {
    write("META-INF/jlint-presets/jlint-presets.properties", "module.0=m1\nmodule.1=m2\n");
    write("jlint/presets/a.yml", "rules: {}\n");
    write("META-INF/jlint-presets/m1/jlint/presets/a.yml", "rules: {}\n");
    write("META-INF/jlint-presets/m2/jlint/presets/a.yml", "rules: {}\n");
    write("META-INF/jlint-presets/m2/jlint/other.txt", "x");
    assertEquals(3, find("jlint/presets/a.yml").size());
    assertEquals(0, find("jlint/other.txt").size());
    assertEquals(0, find("jlint/presets/missing.yml").size());
  }
}
