/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.Locale;

/**
 * The broad topic a rule belongs to.
 *
 * <p>Categories group rules in documentation and reports. They have no effect on how a rule runs.
 */
public enum Category {

  /** Formatting, naming and other conventions that do not change behavior. */
  STYLE,

  /** How types, members and files are organized, such as member ordering. */
  STRUCTURE,

  /** Code that is likely to be a bug or to behave in a surprising way. */
  CORRECTNESS,

  /** Code that allocates, copies or computes more than it needs to. */
  PERFORMANCE,

  /** The presence, shape and tags of documentation comments. */
  DOCS,

  /** Spelling, grammar and wording in comments and documentation. */
  GRAMMAR,

  /** APIs or language features that are unavailable or unsafe on some target platforms. */
  PLATFORM;

  /**
   * Returns the name of this category as written in documentation and reports.
   *
   * @return the lower-case name, such as {@code "style"}
   */
  public String id() {
    return name().toLowerCase(Locale.ROOT);
  }
}
