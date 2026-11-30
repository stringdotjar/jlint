/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.Locale;

/**
 * How much compiler work a rule needs before it can run.
 *
 * <p>The tier lets tools skip expensive analysis when no enabled rule needs it. A rule only receives what its tier
 * guarantees; see {@link RuleContext#typed()}.
 */
public enum Tier {

  /**
   * The rule only needs the parsed syntax tree, the source text and the comments.
   *
   * <p>Syntax rules run on any file that parses, even when its dependencies are not on the class path.
   */
  SYNTAX,

  /**
   * The rule needs symbols and types, which requires the file to be attributed by the compiler.
   *
   * <p>Typed rules only run when the engine was given a class path that lets the compiler resolve types.
   */
  TYPED;

  /**
   * Returns the name of this tier as written in documentation and reports.
   *
   * @return the lower-case name, such as {@code "syntax"}
   */
  public String id() {
    return name().toLowerCase(Locale.ROOT);
  }
}
