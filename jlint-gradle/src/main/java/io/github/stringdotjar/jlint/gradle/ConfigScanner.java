/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;

/**
 * Reads the few facts about a {@code jlint.yml} that the plugin needs before the linter runs.
 *
 * <p>The plugin must know which files a configuration pulls in through {@code extends:} so that changing one of
 * them re-runs the lint task, and whether LanguageTool is enabled so that its jar joins the worker class path. The
 * linter itself validates everything; this scanner is lenient and simply ignores anything it does not understand,
 * such as a file with broken YAML.
 *
 * <p>Merging follows the linter's rules for these two settings: extended files are visited first, in order, and
 * the last file that sets a value wins.
 */
public final class ConfigScanner {

  private static final String PRESET_PREFIX = "jlint:";

  private ConfigScanner() {}

  /**
   * Scans a configuration file and everything it extends.
   *
   * @param file the main configuration file
   * @return the files involved and the merged settings
   */
  public static ConfigInfo scan(Path file) {
    State state = new State();
    visit(file.toAbsolutePath().normalize(), state);
    if (!state.baseline.isEmpty()) {
      state.files.add(state.baseline);
    }
    return new ConfigInfo(List.copyOf(state.files), state.languageTool, state.baseline);
  }

  private static void visit(Path file, State state) {
    if (!state.visiting.add(file)) {
      return;
    }
    state.files.add(file.toString());
    Object root;
    try {
      root = new Load(LoadSettings.builder().build()).loadFromString(Files.readString(file, StandardCharsets.UTF_8));
    } catch (IOException | YamlEngineException | ClassCastException e) {
      return;
    }
    if (!(root instanceof Map<?, ?> map)) {
      return;
    }
    Path directory = file.getParent() == null ? file : file.getParent();
    if (map.get("extends") instanceof List<?> entries) {
      List<Object> copy = new ArrayList<>(entries);
      for (Object entry : copy) {
        if (entry instanceof String name && !name.startsWith(PRESET_PREFIX) && !name.isBlank()) {
          visit(directory.resolve(name).toAbsolutePath().normalize(), state);
        }
      }
    }
    if (map.get("grammar") instanceof Map<?, ?> grammar && grammar.get("languagetool") instanceof Map<?, ?> tool
        && tool.get("enabled") instanceof Boolean enabled) {
      state.languageTool = enabled;
    }
    if (map.get("baseline") instanceof String name && !name.isBlank()) {
      state.baseline = directory.resolve(name).toAbsolutePath().normalize().toString();
    }
  }

  private static final class State {

    private final Set<Path> visiting = new LinkedHashSet<>();
    private final Set<String> files = new LinkedHashSet<>();
    private String baseline = "";
    private boolean languageTool;
  }
}
