/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.List;
import java.util.Map;

/**
 * The value type of a rule option.
 *
 * <p>Each type has one canonical Java representation, which is what {@link OptionSpec#normalize(Object)} returns and
 * what {@link RuleOptions} hands to rules.
 */
public enum OptionType {

  /** A single string, represented as {@link String}. */
  STRING("string"),

  /** A whole number that fits in an {@code int}, represented as {@link Integer}. */
  INT("int"),

  /** {@code true} or {@code false}, represented as {@link Boolean}. */
  BOOL("bool"),

  /** A list of strings, represented as an unmodifiable {@link List} of {@link String}. */
  STRING_LIST("string list"),

  /**
   * A mapping from string keys to string values, represented as an unmodifiable {@link Map}.
   *
   * <p>The map keeps the order in which the keys were written.
   */
  STRING_MAP("string map"),

  /**
   * One string out of a fixed set of allowed values, represented as {@link String}.
   *
   * <p>The allowed values are listed in {@link OptionSpec#allowedValues()}.
   */
  ENUM("enum");

  private final String displayName;

  OptionType(String displayName) {
    this.displayName = displayName;
  }

  /**
   * Returns a short human-readable name for this type, used in error messages and documentation.
   *
   * @return the name, such as {@code "string list"}
   */
  public String displayName() {
    return displayName;
  }
}
