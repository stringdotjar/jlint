/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.docs;

import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The level every rule has in each built-in preset.
 *
 * <p>The levels are not read from the preset files directly. Instead each preset is loaded through the real
 * {@link ConfigLoader}, exactly as a {@code jlint.yml} that only says {@code extends: [jlint:<name>]} would be, so
 * the documentation shows what users get, including the default levels from rule metadata and the fragments that
 * every rule module adds.
 *
 * @param presets the preset names, such as {@code recommended}, in documentation order
 * @param levels the level of every rule, keyed by preset name and then by rule identifier
 */
record PresetLevels(List<String> presets, Map<String, Map<String, Level>> levels) {

  /**
   * Creates the levels from already computed values.
   *
   * @param presets the preset names
   * @param levels the levels keyed by preset name and rule identifier
   */
  PresetLevels {
    presets = List.copyOf(presets);
    levels = Map.copyOf(levels);
  }

  /**
   * Resolves every built-in preset against a registry.
   *
   * @param registry the rules to resolve the presets for
   * @param loader the class loader that finds the {@code jlint/presets/<name>.yml} fragments
   * @return the levels of every built-in preset
   * @throws IllegalStateException if a preset is invalid
   */
  static PresetLevels resolve(RuleRegistry registry, ClassLoader loader) {
    ConfigLoader config = new ConfigLoader(registry, loader);
    Path base = Path.of("").toAbsolutePath();
    Map<String, Map<String, Level>> levels = new LinkedHashMap<>();
    for (String preset : ConfigLoader.BUILT_IN_PRESETS) {
      String name = ConfigLoader.PRESET_PREFIX + preset;
      try {
        String yaml = "extends:\n  - " + Yaml.quote(name) + "\n";
        levels.put(preset, Map.copyOf(config.parse(yaml, base, name).forFile(base.resolve("Example.java")).levels()));
      } catch (ConfigException e) {
        throw new IllegalStateException("The preset " + name + " is invalid: " + e.getMessage(), e);
      }
    }
    return new PresetLevels(ConfigLoader.BUILT_IN_PRESETS, levels);
  }

  /**
   * Returns the level of a rule in a preset.
   *
   * @param preset the preset name, such as {@code strict}
   * @param ruleId the rule identifier
   * @return the level, {@link Level#OFF} when the preset does not know the rule
   */
  Level level(String preset, String ruleId) {
    return levels.getOrDefault(preset, Map.of()).getOrDefault(ruleId, Level.OFF);
  }
}
