/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.Locale;

/**
 * Which kind of documentation comment a project writes.
 *
 * <p>Java supports classic comments that start with {@code /**} and, since Java 23, Markdown comments made of lines
 * that start with {@code ///}. Documentation rules use this setting to decide which form to expect.
 */
public enum DocStyle {

  /** Documentation comments are written as {@code ///} Markdown comments. */
  MARKDOWN,

  /** Documentation comments are written as classic {@code /**} comments with HTML. */
  CLASSIC,

  /** Both forms are accepted. */
  EITHER;

  /**
   * Parses a style from its configuration name.
   *
   * @param text the style name, such as {@code "markdown"}, {@code "classic"} or {@code "either"}; case is ignored
   * @return the matching style
   * @throws IllegalArgumentException if {@code text} is not the name of a style
   */
  public static DocStyle parse(String text) {
    String key = text.strip().toLowerCase(Locale.ROOT);
    for (DocStyle style : values()) {
      if (style.id().equals(key)) {
        return style;
      }
    }
    throw new IllegalArgumentException(
        "Unknown documentation style '" + text + "'; expected one of markdown, classic, either.");
  }

  /**
   * Returns the name of this style as written in configuration files.
   *
   * @return the lower-case name, such as {@code "markdown"}
   */
  public String id() {
    return name().toLowerCase(Locale.ROOT);
  }
}
