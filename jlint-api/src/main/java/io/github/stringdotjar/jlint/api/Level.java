/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.Locale;

/**
 * How seriously a finding is treated.
 *
 * <p>Levels are ordered from least to most severe, so {@link #compareTo(Enum)} can be used to compare them. A rule
 * set to {@link #OFF} does not run at all. In configuration files a level is written in lower case, for example
 * {@code warn}.
 */
public enum Level {

  /** The rule is disabled and never runs. */
  OFF,

  /** The finding is informational and never fails a build. */
  INFO,

  /**
   * The finding is a warning.
   *
   * <p>Tools may be configured to fail on warnings.
   */
  WARN,

  /** The finding is an error and fails the build by default. */
  ERROR;

  /**
   * Parses a level from its configuration name.
   *
   * <p>Parsing ignores case and surrounding whitespace, so {@code "Warn"} and {@code " warn "} both give
   * {@link #WARN}.
   *
   * @param text the level name, such as {@code "off"}, {@code "info"}, {@code "warn"} or {@code "error"}
   * @return the matching level
   * @throws IllegalArgumentException if {@code text} is not the name of a level
   */
  public static Level parse(String text) {
    String key = text.strip().toLowerCase(Locale.ROOT);
    for (Level level : values()) {
      if (level.id().equals(key)) {
        return level;
      }
    }
    throw new IllegalArgumentException("Unknown level '" + text + "'; expected one of off, info, warn, error.");
  }

  /**
   * Returns the name of this level as written in configuration files.
   *
   * @return the lower-case name, such as {@code "warn"}
   */
  public String id() {
    return name().toLowerCase(Locale.ROOT);
  }

  /**
   * Tells whether a rule at this level runs.
   *
   * @return {@code true} for every level except {@link #OFF}
   */
  public boolean enabled() {
    return this != OFF;
  }

  /**
   * Tells whether this level is at least as severe as another one.
   *
   * @param other the level to compare against
   * @return {@code true} if this level is equal to or more severe than {@code other}
   */
  public boolean atLeast(Level other) {
    return compareTo(other) >= 0;
  }
}
