/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.RuleOptions;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The resolved level and options of every registered rule for one file.
 *
 * <p>Every rule the configuration was validated against has an entry, even when the configuration never mentions
 * it; such rules are {@link Level#OFF} unless a preset enabled them. Instances are immutable and safe to share
 * between threads.
 */
public final class RuleSettings {

  private final Map<String, Level> levels;
  private final Map<String, RuleOptions> options;
  private final List<String> enabled;

  RuleSettings(Map<String, Level> levels, Map<String, RuleOptions> options) {
    this.levels = Collections.unmodifiableMap(levels);
    this.options = Collections.unmodifiableMap(options);
    List<String> list = new ArrayList<>();
    for (Map.Entry<String, Level> entry : levels.entrySet()) {
      if (entry.getValue().enabled()) {
        list.add(entry.getKey());
      }
    }
    this.enabled = List.copyOf(list);
  }

  /**
   * Returns the level of a rule.
   *
   * @param ruleId the rule identifier
   * @return the level
   * @throws IllegalArgumentException if the rule is not registered
   */
  public Level level(String ruleId) {
    Level level = levels.get(ruleId);
    if (level == null) {
      throw new IllegalArgumentException("Unknown rule '" + ruleId + "'.");
    }
    return level;
  }

  /**
   * Returns the options of a rule, with defaults filled in.
   *
   * @param ruleId the rule identifier
   * @return the options
   * @throws IllegalArgumentException if the rule is not registered
   */
  public RuleOptions options(String ruleId) {
    RuleOptions value = options.get(ruleId);
    if (value == null) {
      throw new IllegalArgumentException("Unknown rule '" + ruleId + "'.");
    }
    return value;
  }

  /**
   * Tells whether a rule runs on the file.
   *
   * @param ruleId the rule identifier
   * @return {@code true} if the rule's level is not {@link Level#OFF}
   * @throws IllegalArgumentException if the rule is not registered
   */
  public boolean enabled(String ruleId) {
    return level(ruleId).enabled();
  }

  /**
   * Returns the identifiers of every rule that runs on the file, sorted.
   *
   * @return an unmodifiable sorted list
   */
  public List<String> enabledRules() {
    return enabled;
  }

  /**
   * Returns the level of every registered rule, keyed by identifier and sorted.
   *
   * @return an unmodifiable map
   */
  public Map<String, Level> levels() {
    return levels;
  }
}
