/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.List;
import java.util.Objects;

/**
 * Project-wide settings that every rule may read.
 *
 * <p>These values come from the top-level sections of the configuration file (such as {@code java:},
 * {@code docs:} and {@code grammar:}) and are the same for every file in a run. Per-rule settings live in
 * {@link RuleOptions} instead.
 *
 * @param javaRelease the Java release the sources target, such as {@code 25}; at least {@code 8}
 * @param docStyle which documentation comment form the project writes
 * @param language the BCP 47 language tag of comments and documentation, such as {@code "en-US"}
 * @param words extra words that spelling and grammar rules must accept; never {@code null}
 * @param languageTool whether the optional LanguageTool-backed grammar rules are enabled
 */
public record LintSettings(int javaRelease, DocStyle docStyle, String language, List<String> words,
    boolean languageTool) {

  /** The Java release assumed when the configuration does not name one. */
  public static final int DEFAULT_JAVA_RELEASE = 25;

  /** The language assumed when the configuration does not name one. */
  public static final String DEFAULT_LANGUAGE = "en-US";

  /** The settings used when the configuration does not change anything. */
  public static final LintSettings DEFAULTS =
      new LintSettings(DEFAULT_JAVA_RELEASE, DocStyle.EITHER, DEFAULT_LANGUAGE, List.of(), false);

  /**
   * Creates and validates the settings.
   *
   * @param javaRelease the Java release the sources target
   * @param docStyle which documentation comment form the project writes
   * @param language the language tag of comments and documentation
   * @param words extra words that spelling and grammar rules must accept
   * @param languageTool whether the LanguageTool-backed rules are enabled
   * @throws IllegalArgumentException if {@code javaRelease} is below 8 or {@code language} is blank
   */
  public LintSettings {
    if (javaRelease < 8) {
      throw new IllegalArgumentException("javaRelease must be at least 8, got " + javaRelease);
    }
    Objects.requireNonNull(docStyle, "docStyle");
    if (language.isBlank()) {
      throw new IllegalArgumentException("language must not be blank");
    }
    words = List.copyOf(words);
  }
}
