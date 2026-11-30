/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Properties;
import java.util.TreeSet;

/**
 * A class loader that finds the preset fragments of every module inside the fat jar.
 *
 * <p>Several modules ship a fragment of the same preset under the same resource name,
 * {@code jlint/presets/recommended.yml}, and the configuration loader merges every fragment it finds. A jar cannot
 * hold the same name twice, so the build of the fat jar stores each fragment as
 * {@code META-INF/jlint-presets/<module>/jlint/presets/<name>.yml} and lists the modules in
 * {@code META-INF/jlint-presets/jlint-presets.properties}. This loader answers a request for a preset resource with
 * the ordinary matches plus those relocated copies. Outside the fat jar, where no index exists, it behaves exactly
 * like its parent.
 */
final class PresetLoader extends ClassLoader {

  private static final String PRESETS = "jlint/presets/";
  private static final String RELOCATED = "META-INF/jlint-presets/";

  private final List<String> modules;

  PresetLoader(ClassLoader parent) {
    super(parent);
    this.modules = readIndex(parent);
  }

  private static List<String> readIndex(ClassLoader parent) {
    TreeSet<String> names = new TreeSet<>();
    try (InputStream in = parent.getResourceAsStream(RELOCATED + "jlint-presets.properties")) {
      if (in != null) {
        Properties index = new Properties();
        index.load(in);
        for (String key : index.stringPropertyNames()) {
          names.add(index.getProperty(key).strip());
        }
      }
    } catch (IOException e) {
      // Without a readable index the loader simply behaves like its parent.
    }
    return new ArrayList<>(names);
  }

  @Override
  public Enumeration<URL> getResources(String name) throws IOException {
    if (modules.isEmpty() || !name.startsWith(PRESETS)) {
      return super.getResources(name);
    }
    List<URL> all = new ArrayList<>(Collections.list(super.getResources(name)));
    for (String module : modules) {
      all.addAll(Collections.list(super.getResources(RELOCATED + module + "/" + name)));
    }
    return Collections.enumeration(all);
  }
}
