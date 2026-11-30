/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

/**
 * Writes a count with the right form of its noun, such as {@code 1 error} or {@code 2 errors}.
 *
 * <p>The plugin cannot use the helper of the linter, because the plugin is compiled for an older Java release than
 * the linter, so it keeps this tiny copy.
 */
final class Plural {

  private Plural() {}

  /**
   * Writes a count with a noun.
   *
   * @param count the number of things
   * @param singular the noun used when the count is exactly one
   * @param plural the noun used for every other count
   * @return the count, a space and the matching noun
   */
  static String count(int count, String singular, String plural) {
    return count + " " + (count == 1 ? singular : plural);
  }
}
